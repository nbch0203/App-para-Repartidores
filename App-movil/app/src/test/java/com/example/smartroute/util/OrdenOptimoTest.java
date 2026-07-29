package com.example.smartroute.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

public class OrdenOptimoTest {

    /** Compara con todas las combinaciones posibles, con costes distintos en cada sentido. */
    @Test
    public void encuentraElMejorOrdenConYSinParadaFinal() {
        for (int semilla = 0; semilla < 20; semilla++) {
            double[][] c = aleatoria(8, semilla);
            for (boolean conMeta : new boolean[]{false, true}) {
                int[] o = OrdenOptimo.calcular(c, conMeta);
                esPermutacion(o);
                assertEquals(0, o[0]);
                if (conMeta) assertEquals(7, o[7]);
                assertEquals(porFuerzaBruta(c, new int[]{0, 1, 2, 3, 4, 5, 6, 7}, 1, conMeta ? 6 : 7),
                        OrdenOptimo.total(o, c), 1e-6);
            }
        }
    }

    /** Una calle de sentido único hace cara la vuelta: el orden tiene que seguir el sentido permitido. */
    @Test
    public void respetaElSentidoDeLasCalles() {
        double[][] c = {{0, 5, 5, 5}, {9, 0, 90, 90}, {9, 1, 0, 90}, {9, 90, 1, 0}};
        assertArrayEquals(new int[]{0, 3, 2, 1}, OrdenOptimo.calcular(c, false));
    }

    @Test
    public void conCienPuntosNoPierdeNingunoYRespetaLosExtremos() {
        int[] o = OrdenOptimo.calcular(aleatoria(100, 1), true);
        esPermutacion(o);
        assertEquals(0, o[0]);
        assertEquals(99, o[99]);
    }

    @Test
    public void conDosOTresPuntosNoFalla() {
        assertArrayEquals(new int[]{0, 1}, OrdenOptimo.calcular(aleatoria(2, 1), true));
        assertArrayEquals(new int[]{0, 1, 2}, OrdenOptimo.calcular(aleatoria(3, 1), true));
        esPermutacion(OrdenOptimo.calcular(aleatoria(3, 1), false));
        esPermutacion(OrdenOptimo.calcular(aleatoria(4, 1), true));
    }

    private static double[][] aleatoria(int n, int semilla) {
        Random r = new Random(semilla);
        double[][] c = new double[n][n];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) c[i][j] = i == j ? 0 : 1 + r.nextInt(600);
        return c;
    }

    private static double porFuerzaBruta(double[][] c, int[] o, int i, int hasta) {
        if (i > hasta) return OrdenOptimo.total(o, c);
        double mejor = Double.MAX_VALUE;
        for (int j = i; j <= hasta; j++) {
            int[] p = o.clone();
            p[i] = o[j];
            p[j] = o[i];
            mejor = Math.min(mejor, porFuerzaBruta(c, p, i + 1, hasta));
        }
        return mejor;
    }

    private static void esPermutacion(int[] o) {
        int[] s = o.clone();
        Arrays.sort(s);
        for (int i = 0; i < s.length; i++) assertEquals(i, s[i]);
    }
}
