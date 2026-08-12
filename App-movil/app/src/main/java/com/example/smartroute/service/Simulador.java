package com.example.smartroute.service;

import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.example.smartroute.util.DistanciaUtils;

import java.util.List;

/**
 * Recorre un camino publicando posiciones como si fueran del GPS, para probar la navegación sin
 * moverse. Mientras está activo se ignoran las lecturas reales. Solo se ofrece en la versión de pruebas.
 */
public final class Simulador {

    private static final long PASO_MS = 500;
    /** Unos 180 km/h: 5 km en menos de dos minutos. */
    private static final double METROS_POR_PASO = 25;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable PASO = Simulador::paso;

    @Nullable
    private static List<double[]> camino;
    private static double recorrido;
    @Nullable
    private static Location anterior;

    private Simulador() {
    }

    public static boolean activo() {
        return camino != null;
    }

    /** @param puntos pares {lat, lon}; al llegar al último se queda allí hasta {@link #parar} */
    public static void recorrer(List<double[]> puntos) {
        parar();
        camino = puntos;
        recorrido = 0;
        paso();
    }

    public static void parar() {
        MAIN.removeCallbacks(PASO);
        camino = null;
        anterior = null;
    }

    private static void paso() {
        if (camino == null) return;
        double[] p = puntoA(camino, recorrido);
        Location l = new Location("simulador");
        l.setLatitude(p[0]);
        l.setLongitude(p[1]);
        l.setAccuracy(5);
        l.setTime(System.currentTimeMillis());
        l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        if (anterior != null && anterior.distanceTo(l) > 1) {
            l.setBearing(anterior.bearingTo(l));
            l.setSpeed(12);
        }
        anterior = l;
        recorrido += METROS_POR_PASO;
        UbicacionLiveData.get().setValue(l);
        MAIN.postDelayed(PASO, PASO_MS);
    }

    /** Punto a esa distancia del principio; el último si el camino es más corto. */
    static double[] puntoA(List<double[]> puntos, double metros) {
        for (int i = 1; i < puntos.size(); i++) {
            double[] a = puntos.get(i - 1), b = puntos.get(i);
            double tramo = DistanciaUtils.kmEntre(a[0], a[1], b[0], b[1]) * 1000;
            if (metros < tramo) {
                double t = metros / tramo;
                return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
            }
            metros -= tramo;
        }
        return puntos.get(puntos.size() - 1);
    }
}
