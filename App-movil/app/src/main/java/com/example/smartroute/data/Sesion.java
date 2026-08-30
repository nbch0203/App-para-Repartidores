package com.example.smartroute.data;

import android.content.Context;
import android.content.SharedPreferences;

/** Guarda qué repartidor tiene la sesión abierta. 0 = nadie. */
public class Sesion {

    private static final String NOMBRE = "smartroute_sesion";
    private static final String KEY_USUARIO = "usuario_id";

    private final SharedPreferences prefs;

    public Sesion(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(NOMBRE, Context.MODE_PRIVATE);
    }

    public boolean haySesion() {
        return usuarioId() > 0;
    }

    public long usuarioId() {
        return prefs.getLong(KEY_USUARIO, 0L);
    }

    public void entrar(long usuarioId) {
        prefs.edit().putLong(KEY_USUARIO, usuarioId).apply();
    }

    public void salir() {
        prefs.edit().putLong(KEY_USUARIO, 0L).apply();
    }
}
