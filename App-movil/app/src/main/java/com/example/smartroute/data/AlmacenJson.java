package com.example.smartroute.data;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Único punto del proyecto que sabe de ficheros y de Gson. Todas las rutas son relativas a
 * {@code filesDir} y se construyen con los helpers estáticos de los repositorios, nunca a mano.
 */
public class AlmacenJson {

    private static final String TAG = "AlmacenJson";

    private final File dir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private volatile Runnable alFallarEscritura = () -> { };

    public AlmacenJson(Context context) {
        this(context.getApplicationContext().getFilesDir());
    }

    /** Sobre una carpeta cualquiera; se usa en los tests, que no tienen Context. */
    public AlmacenJson(File dir) {
        this.dir = dir;
    }

    /** A quién avisar si algo no se pudo guardar; se llama en el hilo que escribía. */
    public void setAlFallarEscritura(Runnable aviso) {
        alFallarEscritura = aviso;
    }

    /** Devuelve el fichero y se asegura de que su carpeta padre existe. */
    public synchronized File fichero(String rutaRelativa) {
        File f = new File(dir, rutaRelativa);
        File padre = f.getParentFile();
        if (padre != null && !padre.exists() && !padre.mkdirs()) {
            Log.w(TAG, "No se pudo crear la carpeta " + padre);
        }
        return f;
    }

    public synchronized boolean existe(String rutaRelativa) {
        return new File(dir, rutaRelativa).exists();
    }

    @Nullable
    public <T> T leer(String rutaRelativa, Class<T> tipo) {
        return leer(rutaRelativa, (Type) tipo);
    }

    /**
     * Para listas y genéricos: {@code new TypeToken<List<X>>(){}.getType()}. Un JSON ilegible se aparta
     * como ".corrupto": el llamante lo tratará como vacío y, si no, lo sobrescribiría.
     */
    @Nullable
    public synchronized <T> T leer(String rutaRelativa, Type tipo) {
        File f = new File(dir, rutaRelativa);
        if (!f.exists()) return null;
        try {
            String json = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            return gson.fromJson(json, tipo);
        } catch (JsonParseException e) {
            Log.e(TAG, "JSON ilegible en " + rutaRelativa, e);
            apartarCorrupto(f);
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Error leyendo " + rutaRelativa, e);
            return null;
        }
    }

    private static void apartarCorrupto(File f) {
        try {
            Files.move(f.toPath(), new File(f.getPath() + ".corrupto").toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Log.e(TAG, "No se pudo apartar " + f, e);
        }
    }

    /** Serializa en el hilo llamante (evita ConcurrentModification si el objeto cambia después). */
    public String aJson(Object objeto) {
        return gson.toJson(objeto);
    }

    /**
     * Escribe en un temporal y lo renombra: si el proceso muere o el disco se llena a medias, el
     * fichero anterior sigue entero.
     */
    public synchronized void escribir(String rutaRelativa, String json) {
        File destino = fichero(rutaRelativa);
        File tmp = new File(destino.getPath() + ".tmp");
        try {
            try (FileOutputStream os = new FileOutputStream(tmp)) {
                os.write(json.getBytes(StandardCharsets.UTF_8));
                os.getFD().sync();
            }
            Files.move(tmp.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            Log.e(TAG, "Error guardando " + rutaRelativa, e);
            alFallarEscritura.run();
        }
    }

    public void guardar(String rutaRelativa, Object objeto) {
        escribir(rutaRelativa, aJson(objeto));
    }

    public synchronized boolean borrar(String rutaRelativa) {
        File f = new File(dir, rutaRelativa);
        return !f.exists() || f.delete();
    }

    public synchronized boolean borrarCarpeta(String carpeta) {
        return borrarRecursivo(new File(dir, carpeta));
    }

    private static boolean borrarRecursivo(File f) {
        if (f == null || !f.exists()) return true;
        File[] hijos = f.listFiles();
        if (hijos != null) {
            for (File h : hijos) borrarRecursivo(h);
        }
        return f.delete();
    }

    public synchronized boolean renombrar(String origen, String destino) {
        File o = new File(dir, origen);
        return o.exists() && o.renameTo(fichero(destino));
    }

    /** Nombres de los ficheros que hay dentro de una carpeta del almacén (vacío si no existe). */
    public synchronized java.util.List<String> listarFicheros(String carpeta) {
        java.util.List<String> out = new java.util.ArrayList<>();
        File c = new File(dir, carpeta);
        File[] hijos = c.listFiles();
        if (hijos != null) {
            for (File h : hijos) if (h.isFile()) out.add(h.getName());
        }
        return out;
    }
}
