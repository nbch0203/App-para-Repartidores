package com.example.smartroute.data;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.Usuario;
import com.google.gson.Gson;

import java.io.File;
import java.io.FileReader;
import java.io.Reader;

/** Lee los JSON de la versión de un solo repartidor, para migrarlos (ver {@link MigracionUsuarios}). */
public class Serializacion {

    private static final String TAG = "Serializacion";
    private static final String FICHERO_RUTA = "ruta.json";
    private static final String FICHERO_USUARIO = "usuario.json";

    private final File dir;
    private final Gson gson = new Gson();

    public Serializacion(Context context) {
        this.dir = context.getApplicationContext().getFilesDir();
    }

    @Nullable
    public synchronized Ruta cargarRuta() {
        return cargar(FICHERO_RUTA, Ruta.class);
    }

    @Nullable
    public synchronized Usuario cargarUsuario() {
        return cargar(FICHERO_USUARIO, Usuario.class);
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
