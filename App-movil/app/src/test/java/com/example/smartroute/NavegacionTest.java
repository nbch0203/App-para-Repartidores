package com.example.smartroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.RutaCalculada;
import com.example.smartroute.util.EnrutadorOsrm;
import com.example.smartroute.util.Navegador;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class NavegacionTest {

    /** Ruta recta hacia el norte de 1 km con dos tramos (parada intermedia en 500 m) y giro a la derecha en 200 m. */
    private static RutaCalculada rutaRecta() {
        double lat0 = 40.0, lon = -3.7;
        int n = 11; // 0, 100 m, …, 1000 m
        double[] lats = new double[n], lons = new double[n], acum = new double[n];
        for (int i = 0; i < n; i++) {
            lats[i] = lat0 + i * (100 / 111320.0);
            lons[i] = lon;
            acum[i] = i * 100.0;
        }
        List<RutaCalculada.Paso> pasos1 = Arrays.asList(
                new RutaCalculada.Paso("depart", null, "Calle A", 0, 200, 30, lats[0], lon, 0),
                new RutaCalculada.Paso("turn", "right", "Calle B", 0, 300, 40, lats[2], lon, 2),
                new RutaCalculada.Paso("arrive", null, "", 0, 0, 0, lats[5], lon, 5));
        List<RutaCalculada.Paso> pasos2 = Arrays.asList(
                new RutaCalculada.Paso("depart", null, "Calle B", 0, 500, 60, lats[5], lon, 5),
                new RutaCalculada.Paso("arrive", null, "", 0, 0, 0, lats[10], lon, 10));
        List<RutaCalculada.Tramo> tramos = Arrays.asList(
                new RutaCalculada.Tramo(500, 70, 0, 5, pasos1),
                new RutaCalculada.Tramo(500, 60, 5, 10, pasos2));
        return new RutaCalculada(lats, lons, acum, 1000, 130, tramos, true, "test");
    }

    @Test
    public void decodificaPolylineDeGoogle() {
        // Ejemplo oficial de Google: _p~iF~ps|U_ulLnnqC_mqNvxq`@ → (38.5,-120.2) (40.7,-120.95) (43.252,-126.453)
        List<double[]> pts = invocarDecodificar("_p~iF~ps|U_ulLnnqC_mqNvxq`@");
        assertEquals(3, pts.size());
        assertEquals(38.5, pts.get(0)[0], 1e-5);
        assertEquals(-120.2, pts.get(0)[1], 1e-5);
        assertEquals(40.7, pts.get(1)[0], 1e-5);
        assertEquals(-120.95, pts.get(1)[1], 1e-5);
        assertEquals(43.252, pts.get(2)[0], 1e-5);
        assertEquals(-126.453, pts.get(2)[1], 1e-5);
    }

    @Test
    public void siguienteManiobraYDistancias() {
        RutaCalculada r = rutaRecta();
        // A 50 m del inicio, sobre la ruta
        Navegador.Estado e = Navegador.evaluar(r, 40.0 + 50 / 111320.0, -3.7, 0);
        assertFalse(e.fueraDeRuta);
        assertEquals(0, e.tramo);
        assertNotNull(e.siguientePaso);
        assertEquals("turn", e.siguientePaso.tipo);
        assertEquals(200, e.distanciaAPasoM, 60);       // el giro está a ~150-200 m
        assertEquals(500, e.restanteTramoM, 60);
        assertFalse(e.llegado);
        assertEquals("Gira a la derecha en Calle B", Navegador.instruccion(e.siguientePaso));
    }

    @Test
    public void llegadaYCambioDeTramo() {
        RutaCalculada r = rutaRecta();
        // Junto a la parada intermedia (500 m)
        Navegador.Estado e = Navegador.evaluar(r, 40.0 + 495 / 111320.0, -3.7, 0);
        assertTrue(e.llegado);
        // Más allá, en el segundo tramo
        Navegador.Estado e2 = Navegador.evaluar(r, 40.0 + 700 / 111320.0, -3.7, 1);
        assertEquals(1, e2.tramo);
        assertEquals(300, e2.restanteTramoM, 60);
        assertFalse(e2.llegado);
    }

    @Test
    public void idaYVueltaPorLaMismaCalleNoSaltaDeParada() {
        // Parada 1 a 300 m al norte; la parada 2 obliga a volver por la misma calle
        double g = 100 / 111320.0;
        double[] lats = {40.0, 40.0 + g, 40.0 + 2 * g, 40.0 + 3 * g, 40.0 + 2 * g, 40.0 + g, 40.0};
        double[] lons = new double[7], acum = new double[7];
        Arrays.fill(lons, -3.7);
        // La vuelta va un metro más cerca del repartidor que la ida
        for (int i = 4; i < 7; i++) lons[i] = -3.7 + 1 / 85000.0;
        for (int i = 0; i < 7; i++) acum[i] = i * 100.0;
        List<RutaCalculada.Paso> sinPasos = new ArrayList<>();
        RutaCalculada r = new RutaCalculada(lats, lons, acum, 600, 80, Arrays.asList(
                new RutaCalculada.Tramo(300, 40, 0, 3, sinPasos),
                new RutaCalculada.Tramo(300, 40, 3, 6, sinPasos)), true, "test");

        Navegador.Estado e = Navegador.evaluar(r, 40.0 + 110 / 111320.0, -3.7 + 2 / 85000.0, 0);

        assertEquals(0, e.tramo);
        assertEquals(200, e.restanteTramoM, 1);
        assertFalse(e.fueraDeRuta);
    }

    @Test
    public void enLaPuertaDeLaParadaSeHaLlegadoAunqueLaCalzadaQuedeLejos() {
        // El trazado de la parada intermedia acaba en la calzada, 50 m al oeste del portal
        double lat = 40.0 + 500 / 111320.0, lonPortal = -3.7 + 50 / (111320.0 * Math.cos(Math.toRadians(40)));
        assertFalse(Navegador.evaluar(rutaRecta(), lat, lonPortal, 0).llegado);
        assertTrue(Navegador.junto(lat, lonPortal, lat, lonPortal));
        assertFalse(Navegador.junto(lat, -3.7, lat, lonPortal));
    }

    @Test
    public void pasarDeLargoNoEsHaberLlegado() {
        // 200 m después de la parada intermedia, todavía sin marcarla
        Navegador.Estado e = Navegador.evaluar(rutaRecta(), 40.0 + 700 / 111320.0, -3.7, 0);
        assertFalse(e.llegado);
        assertTrue(e.fueraDeRuta);
    }

    @Test
    public void laUltimaManiobraNoAnunciaLaLlegadaAntesDeTiempo() {
        RutaCalculada.Paso p = new RutaCalculada.Paso("arrive", "left", "", 0, 0, 0, 40.0, -3.7, 0);
        assertEquals("Tu destino está a la izquierda", Navegador.instruccion(p));
    }

    @Test
    public void detectaDesvio() {
        RutaCalculada r = rutaRecta();
        // 300 m al este de la ruta
        Navegador.Estado e = Navegador.evaluar(r, 40.0 + 300 / 111320.0, -3.7 + 300 / (111320.0 * Math.cos(Math.toRadians(40))), 0);
        assertTrue(e.fueraDeRuta);
        assertEquals(300, e.distanciaARutaM, 15);
    }

    @Test
    public void formatoDistancia() {
        assertEquals("360 m", Navegador.formatoDistancia(357));
        assertEquals("1,2 km", Navegador.formatoDistancia(1240));
    }

    /** decodificarPolyline es package-private en util; se accede por reflexión para no abrir la API. */
    private static List<double[]> invocarDecodificar(String s) {
        try {
            java.lang.reflect.Method m = EnrutadorOsrm.class.getDeclaredMethod("decodificarPolyline", String.class);
            m.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<double[]> out = (List<double[]>) m.invoke(null, s);
            return out;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
