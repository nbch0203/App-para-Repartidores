package com.example.smartroute.util;

import java.util.Random;

/**
 * Orden de visita más corto (problema del viajante) sobre una matriz de costes que puede ser
 * asimétrica: por los sentidos de las calles, ir de A a B no cuesta lo mismo que volver.
 * Búsqueda local con sacudidas: en rutas largas da un orden muy bueno, no demostrado como óptimo.
 */
public final class OrdenOptimo {

    private static final int SACUDIDAS = 2000;
    private static final long LIMITE_MS = 1500;

    private OrdenOptimo() {
    }

    /**
     * @param coste   coste[a][b] = coste de ir de a a b
     * @param conMeta true si el último punto es donde tiene que acabar la ruta
     * @return los puntos en orden de visita; el 0 es siempre el primero
     */
    public static int[] calcular(double[][] coste, boolean conMeta) {
        int n = coste.length;
        int ultimo = conMeta ? n - 2 : n - 1;   // última posición que se puede mover
        int[] mejor = new int[n];
        for (int i = 0; i < n; i++) mejor[i] = i;
        if (ultimo < 2) return mejor;

        mejorar(mejor, coste, ultimo);
        double costeMejor = total(mejor, coste);
        Random azar = new Random(1);            // mismas paradas, mismo orden
        long fin = System.nanoTime() + LIMITE_MS * 1_000_000;
        for (int s = 0; s < SACUDIDAS && System.nanoTime() < fin; s++) {
            int[] o = sacudir(mejor, ultimo, azar);
            mejorar(o, coste, ultimo);
            double c = total(o, coste);
            if (c < costeMejor - 1e-6) {
                mejor = o;
                costeMejor = c;
            }
        }
        return mejor;
    }

    static double total(int[] o, double[][] coste) {
        double t = 0;
        for (int i = 1; i < o.length; i++) t += coste[o[i - 1]][o[i]];
        return t;
    }

    /** Intercambia dos bloques vecinos al azar, para salir de un orden que ya no mejora paso a paso. */
    private static int[] sacudir(int[] o, int ultimo, Random azar) {
        int x = 1 + azar.nextInt(ultimo - 1);
        int y = x + 1 + azar.nextInt(ultimo - x);
        int z = y + 1 + azar.nextInt(ultimo - y + 1);
        int[] r = o.clone();
        System.arraycopy(o, y, r, x, z - y);
        System.arraycopy(o, x, r, x + z - y, y - x);
        return r;
    }

    private static void mejorar(int[] o, double[][] coste, int ultimo) {
        boolean cambio = true;
        while (cambio) cambio = invertir(o, coste, ultimo) | mover(o, coste, ultimo);
    }

    /** Da la vuelta a un tramo si así cuesta menos. */
    private static boolean invertir(int[] o, double[][] coste, int ultimo) {
        boolean cambio = false;
        for (int i = 1; i < ultimo; i++) {
            double ida = 0, vuelta = 0;
            for (int j = i + 1; j <= ultimo; j++) {
                ida += coste[o[j - 1]][o[j]];
                vuelta += coste[o[j]][o[j - 1]];
                double antes = coste[o[i - 1]][o[i]] + ida + salida(o, j, j + 1, coste);
                double despues = coste[o[i - 1]][o[j]] + vuelta + salida(o, i, j + 1, coste);
                if (despues < antes - 1e-6) {
                    for (int a = i, b = j; a < b; a++, b--) {
                        int t = o[a];
                        o[a] = o[b];
                        o[b] = t;
                    }
                    cambio = true;
                    break;
                }
            }
        }
        return cambio;
    }

    /** Lleva un bloque de 1 a 3 paradas a otro sitio de la ruta, sin darle la vuelta. */
    private static boolean mover(int[] o, double[][] coste, int ultimo) {
        boolean cambio = false;
        for (int largo = 1; largo <= 3; largo++) {
            for (int i = 1; i + largo - 1 <= ultimo; i++) {
                int f = i + largo - 1;
                double ahorro = coste[o[i - 1]][o[i]] + salida(o, f, f + 1, coste) - salida(o, i - 1, f + 1, coste);
                for (int k = 0; k <= ultimo; k++) {
                    if (k >= i - 1 && k <= f) continue;
                    double extra = coste[o[k]][o[i]] + salida(o, f, k + 1, coste) - salida(o, k, k + 1, coste);
                    if (extra < ahorro - 1e-6) {
                        int[] bloque = java.util.Arrays.copyOfRange(o, i, f + 1);
                        if (k > f) {
                            System.arraycopy(o, f + 1, o, i, k - f);
                            System.arraycopy(bloque, 0, o, k - largo + 1, largo);
                        } else {
                            System.arraycopy(o, k + 1, o, k + 1 + largo, i - k - 1);
                            System.arraycopy(bloque, 0, o, k + 1, largo);
                        }
                        cambio = true;
                        break;
                    }
                }
            }
        }
        return cambio;
    }

    /** Coste entre lo que hay en dos posiciones; 0 si la segunda ya es el final de la ruta. */
    private static double salida(int[] o, int desde, int hasta, double[][] coste) {
        return hasta < o.length ? coste[o[desde]][o[hasta]] : 0;
    }
}
