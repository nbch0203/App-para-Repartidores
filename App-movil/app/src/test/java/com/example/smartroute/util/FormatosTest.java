package com.example.smartroute.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FormatosTest {

    @Test
    public void kmConComa() {
        assertEquals("12,4", Formatos.km(12.44));
    }

    @Test
    public void tarifaConComaOPunto() {
        assertEquals(85, Formatos.tarifaCentimos("0,85"));
        assertEquals(85, Formatos.tarifaCentimos(" 0.85 "));
        assertEquals(10000, Formatos.tarifaCentimos("100"));
    }

    @Test
    public void tarifaVaciaLaQuita() {
        assertEquals(0, Formatos.tarifaCentimos(""));
        assertEquals(0, Formatos.tarifaCentimos("0"));
    }

    @Test
    public void tarifaInvalidaNoSeGuarda() {
        for (String mala : new String[]{"1.2.3", ",", "-1", "100,01", "NaN", "1.234,50"}) {
            assertEquals(mala, -1, Formatos.tarifaCentimos(mala));
        }
    }
}
