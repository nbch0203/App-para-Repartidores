package com.example.smartroute.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GeocoderUtilsTest {

    @Test
    public void otroMunicipioSePregunta() {
        assertTrue(GeocoderUtils.esDudosa("Getafe", 13.0, "calle de toledo 20, Madrid", null, "Madrid"));
        assertTrue(GeocoderUtils.esDudosa("San Sebastián de los Reyes", 18.0, "calle real 15, 1 B", null, "Madrid"));
    }

    @Test
    public void elMunicipioDeLaRutaOElEscritoSeAceptan() {
        assertFalse(GeocoderUtils.esDudosa("Madrid", 9.0, "calle mayor 5, 3 B", null, "Madrid"));
        assertFalse(GeocoderUtils.esDudosa("Getafe", 13.0, "calle real 3, 28901 Getafe", null, "Madrid"));
        assertFalse(GeocoderUtils.esDudosa("Málaga", 400.0, "calle real 3, malaga", null, "Madrid"));
        assertFalse(GeocoderUtils.esDudosa("Leganés", 11.0, "Calle Industria 4", "28914 Leganes", "Madrid"));
    }

    @Test
    public void elNombreDeLaCalleNoCuentaComoMunicipio() {
        assertTrue(GeocoderUtils.esDudosa("Toledo", 70.0, "calle toledo 20", null, "Madrid"));
    }

    @Test
    public void laZonaDeLaEtiquetaMandaSobreLaCiudad() {
        assertTrue(GeocoderUtils.esDudosa("Madrid", 2.0, "Calle Industria 4", "28914 Leganés", "Madrid"));
    }

    @Test
    public void sinMunicipioDecideLaDistancia() {
        assertFalse(GeocoderUtils.esDudosa(null, 2.0, "calle mayor 5", null, "Madrid"));
        assertTrue(GeocoderUtils.esDudosa(null, 9.0, "calle mayor 5", null, "Madrid"));
        assertTrue(GeocoderUtils.esDudosa(null, null, "calle mayor 5", null, null));
    }
}
