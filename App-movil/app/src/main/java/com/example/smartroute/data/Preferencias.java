package com.example.smartroute.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;

/** Ajustes del usuario: tema, tarifa por entrega, etc. */
public class Preferencias {

    /** Tema elegido por el repartidor. */
    public enum Tema {
        AUTOMATICO, CLARO, OSCURO;

        public static Tema de(int v) {
            return v == 1 ? OSCURO : v == 0 ? CLARO : AUTOMATICO;
        }

        public int valor() {
            return this == OSCURO ? 1 : this == CLARO ? 0 : -1;
        }
    }

    private static final String NOMBRE = "smartroute_prefs";
    private static final String KEY_TEMA = "tema";
    /** Clave anterior (switch binario); se migra a {@link #KEY_TEMA} la primera vez. */
    private static final String KEY_TEMA_LEGACY = "modo_oscuro_v2";
    private static final String KEY_TARIFA = "tarifa_entrega_centimos";
    private static final String KEY_PANTALLA_ENCENDIDA = "pantalla_encendida";

    private static final String KEY_WAZE = "navegar_con_waze";
    private static final String KEY_REOPTIMIZAR = "reoptimizar_en_cada_parada";

    private final Context app;
    private final SharedPreferences prefs;

    public Preferencias(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences(NOMBRE, Context.MODE_PRIVATE);
        migrarTemaLegacy();
    }

    /**
     * El switch antiguo dejaba el tema fijado en claro/oscuro sin posibilidad evidente de volver a
     * "automático". Se descarta ese valor: todo el mundo vuelve a seguir al sistema.
     */
    private void migrarTemaLegacy() {
        if (prefs.contains(KEY_TEMA_LEGACY)) {
            prefs.edit().remove(KEY_TEMA_LEGACY).apply();
        }
    }

    // ---- Tema ----

    public Tema getTema() {
        return Tema.de(prefs.getInt(KEY_TEMA, -1));
    }

    public void setTema(Tema tema) {
        prefs.edit().putInt(KEY_TEMA, tema.valor()).apply();
        aplicarTema();
    }

    /** Modo realmente en uso: la elección del usuario o, en automático, el del sistema. */
    public boolean isModoOscuro() {
        Tema t = getTema();
        if (t == Tema.AUTOMATICO) return sistemaEnModoOscuro();
        return t == Tema.OSCURO;
    }

    /** Aplica el tema guardado a toda la app. */
    public void aplicarTema() {
        Tema t = getTema();
        AppCompatDelegate.setDefaultNightMode(
                t == Tema.AUTOMATICO ? AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                        : t == Tema.OSCURO ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO);
    }

    private boolean sistemaEnModoOscuro() {
        int flags = app.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return flags == Configuration.UI_MODE_NIGHT_YES;
    }

    // ---- Ganancias ----

    /** La tarifa es de cada repartidor, no del móvil. */
    static String claveTarifa(long usuarioId) {
        return KEY_TARIFA + "_u" + usuarioId;
    }

    /** Lo que cobra ese repartidor por entrega, en céntimos (0 = no mostrar ganancias). */
    public int getTarifaCentimos(long usuarioId) {
        return prefs.getInt(claveTarifa(usuarioId), 0);
    }

    public void setTarifaCentimos(long usuarioId, int centimos) {
        prefs.edit().putInt(claveTarifa(usuarioId), Math.max(0, centimos)).apply();
    }

    // ---- Navegación ----

    /** Mantener la pantalla encendida mientras la ruta está en curso. */
    public boolean isPantallaEncendida() {
        return prefs.getBoolean(KEY_PANTALLA_ENCENDIDA, true);
    }

    public void setPantallaEncendida(boolean activado) {
        prefs.edit().putBoolean(KEY_PANTALLA_ENCENDIDA, activado).apply();
    }

    /** App con la que se navega a cada parada: Waze o, si no, Google Maps. */
    public boolean isWaze() {
        return prefs.getBoolean(KEY_WAZE, false);
    }

    public void setWaze(boolean waze) {
        prefs.edit().putBoolean(KEY_WAZE, waze).apply();
    }

    /** Volver a ordenar lo que queda cada vez que se marca una parada. */
    public boolean isReoptimizar() {
        return prefs.getBoolean(KEY_REOPTIMIZAR, false);
    }

    public void setReoptimizar(boolean activado) {
        prefs.edit().putBoolean(KEY_REOPTIMIZAR, activado).apply();
    }
}
