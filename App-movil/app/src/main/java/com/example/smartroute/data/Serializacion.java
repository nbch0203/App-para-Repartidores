package com.example.smartroute.data;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.Usuario;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;

/** Persistencia local en JSON (Gson) dentro de {@code filesDir}. */
public class Serializacion {

    private static final String TAG = "Serializacion";
    private static final String FICHERO_RUTA = "ruta.json";
    private static final String FICHERO_USUARIO = "usuario.json";

    private final File dir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public Serializacion(Context context) {
        this.dir = context.getApplicationContext().getFilesDir();
    }

    public synchronized void guardarRuta(Ruta ruta) {
        guardar(FICHERO_RUTA, ruta);
    }

    /** Serializa en el hilo llamante (evita ConcurrentModification si la ruta cambia mientras se escribe). */
    public String rutaAJson(Ruta ruta) {
        return gson.toJson(ruta);
    }

    public synchronized void escribirRutaJson(String json) {
        File f = new File(dir, FICHERO_RUTA);
        try (Writer w = new FileWriter(f)) {
            w.write(json);
        } catch (IOException e) {
            Log.e(TAG, "Error guardando " + FICHERO_RUTA, e);
        }
    }

    @Nullable
    public synchronized Ruta cargarRuta() {
        return cargar(FICHERO_RUTA, Ruta.class);
    }

    public synchronized void guardarUsuario(Usuario usuario) {
        guardar(FICHERO_USUARIO, usuario);
    }

    @Nullable
    public synchronized Usuario cargarUsuario() {
        return cargar(FICHERO_USUARIO, Usuario.class);
    }

    public synchronized void borrarRuta() {
        File f = new File(dir, FICHERO_RUTA);
        if (f.exists() && !f.delete()) Log.w(TAG, "No se pudo borrar " + f);
    }

    private void guardar(String nombre, Object objeto) {
        File f = new File(dir, nombre);
        try (Writer w = new FileWriter(f)) {
            gson.toJson(objeto, w);
        } catch (IOException e) {
            Log.e(TAG, "Error guardando " + nombre, e);
        }
    }

    @Nullable
    private <T> T cargar(String nombre, Class<T> tipo) {
        File f = new File(dir, nombre);
        if (!f.exists()) return null;
        try (Reader r = new FileReader(f)) {
            return gson.fromJson(r, tipo);
        } catch (Exception e) {
            Log.e(TAG, "Error leyendo " + nombre, e);
            return null;
        }
    }
}
