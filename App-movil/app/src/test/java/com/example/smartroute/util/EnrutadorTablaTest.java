package com.example.smartroute.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Lectura del servicio {@code table} de OSRM: tiempos en coche entre todos los puntos. */
public class EnrutadorTablaTest {

    @Test
    public void leeLosTiemposDeCadaSentido() throws Exception {
        double[][] t = EnrutadorOsrm.parsearTabla(
                "{\"code\":\"Ok\",\"durations\":[[0,362.6],[428.1,0]]}", 2);
        assertNotNull(t);
        assertEquals(362.6, t[0][1], 0);
        assertEquals(428.1, t[1][0], 0);
    }

    @Test
    public void sinCaminoEntreDosPuntosSeEvitaSinDescartarElResto() throws Exception {
        double[][] t = EnrutadorOsrm.parsearTabla(
                "{\"code\":\"Ok\",\"durations\":[[0,null],[10,0]]}", 2);
        assertNotNull(t);
        assertTrue(t[0][1] > 100000);
    }

    @Test
    public void respuestasInutilizablesDevuelvenNull() throws Exception {
        assertNull(EnrutadorOsrm.parsearTabla("{\"code\":\"TooBig\",\"message\":\"Too many table coordinates\"}", 2));
        assertNull(EnrutadorOsrm.parsearTabla("{\"code\":\"Ok\"}", 2));
        assertNull(EnrutadorOsrm.parsearTabla("{\"code\":\"Ok\",\"durations\":[[0,1],[1,0]]}", 3));
    }
}
