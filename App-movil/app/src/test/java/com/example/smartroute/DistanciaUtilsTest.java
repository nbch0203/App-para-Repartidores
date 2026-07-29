package com.example.smartroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.Parada;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.GeocoderUtils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DistanciaUtilsTest {

    private static Parada p(long id, double lat, double lng) {
        return new Parada(id, "PKG-" + id, "D" + id, "Dir " + id, "Zona", lat, lng, "09:00");
    }

    @Test
    public void haversineMadridBarcelona() {
        // Madrid (40.4168, -3.7038) → Barcelona (41.3874, 2.1686) ≈ 505 km
        double km = DistanciaUtils.kmEntre(40.4168, -3.7038, 41.3874, 2.1686);
        assertEquals(505, km, 3);
    }

    @Test
    public void distanciaTotalSumaTramos() {
        List<Parada> ps = Arrays.asList(p(1, 0, 0), p(2, 0, 1), p(3, 0, 2));
        double total = DistanciaUtils.distanciaTotalKm(ps);
        double tramo = DistanciaUtils.kmEntre(0, 0, 0, 1);
        assertEquals(2 * tramo, total, 0.001);
    }

    @Test
    public void minutosConduccion() {
        assertEquals(60, DistanciaUtils.minutosConduccion(DistanciaUtils.VELOCIDAD_MEDIA_KMH));
        assertEquals(0, DistanciaUtils.minutosConduccion(0));
    }

    @Test
    public void vecinoMasCercanoRespetaPrimeraYUltima() {
        Parada lejos = p(1, 10, 10);
        Parada cerca = p(2, 0.01, 0.01);
        Parada medio = p(3, 1, 1);
        Parada fija = p(4, 5, 5);
        fija.setOrden(Parada.Orden.PRIMERA);
        Parada ultima = p(5, 0.02, 0.02);
        ultima.setOrden(Parada.Orden.ULTIMA);

        List<Parada> orden = DistanciaUtils.ordenarVecinoMasCercano(
                new ArrayList<>(Arrays.asList(lejos, cerca, medio, fija, ultima)), 0.0, 0.0);

        assertEquals(5, orden.size());
        assertEquals(fija, orden.get(0));    // PRIMERA
        assertEquals(medio, orden.get(1));   // más cercana a la PRIMERA (5,5), no al origen (0,0)
        assertEquals(cerca, orden.get(2));
        assertEquals(lejos, orden.get(3));
        assertEquals(ultima, orden.get(4));  // ULTIMA
    }

    @Test
    public void laCiudadSoloSeAnadeSiLaDireccionNoLaTrae() {
        assertEquals("Calle Rosales 8, Alcalá de Henares", GeocoderUtils.conCiudad("Calle Rosales 8", "Alcalá de Henares"));
        assertEquals("C/ Rosales 8, ALCALA DE HENARES", GeocoderUtils.conCiudad("C/ Rosales 8, ALCALA DE HENARES", "Alcalá de Henares"));
        assertEquals("Calle Rosales 8", GeocoderUtils.conCiudad("Calle Rosales 8", null));
    }

    @Test
    public void completadasSeMantienenAlPrincipio() {
        Parada hecha = p(1, 10, 10);
        hecha.marcarEntregado();
        Parada a = p(2, 1, 1);
        Parada b = p(3, 0.1, 0.1);
        List<Parada> orden = DistanciaUtils.ordenarVecinoMasCercano(Arrays.asList(a, hecha, b), null, null);
        assertEquals(hecha, orden.get(0));
        // Sin origen explícito se parte de la última completada (10,10): la más cercana es (1,1)
        assertEquals(a, orden.get(1));
        assertEquals(b, orden.get(2));
        assertTrue(orden.get(0).isCompletada());
    }
}
