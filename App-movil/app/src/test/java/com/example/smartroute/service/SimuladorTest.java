package com.example.smartroute.service;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class SimuladorTest {

    @Test
    public void avanzaPorElCaminoYSeQuedaAlFinal() {
        // Dos tramos de 0,001° de latitud (111,19 m cada uno), con un punto repetido en medio
        List<double[]> camino = Arrays.asList(new double[]{40, -3}, new double[]{40.001, -3},
                new double[]{40.001, -3}, new double[]{40.002, -3});

        assertArrayEquals(new double[]{40, -3}, Simulador.puntoA(camino, 0), 1e-9);
        assertEquals(40.0015, Simulador.puntoA(camino, 111.19 * 1.5)[0], 1e-5);
        assertArrayEquals(new double[]{40.002, -3}, Simulador.puntoA(camino, 5000), 1e-9);
    }
}
