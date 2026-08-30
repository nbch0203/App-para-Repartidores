package com.example.smartroute.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.DiaHistorico;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.TipoIncidencia;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/**
 * Historial con varias rutas el mismo día. Es el punto donde era fácil perder entregas: antes se
 * guardaba una sola cifra por fecha, así que abrir una ruta vacía ponía el día a cero.
 */
public class HistorialPorRutaTest {

    @Rule
    public TemporaryFolder carpeta = new TemporaryFolder();

    private AlmacenJson almacen;

    @Before
    public void preparar() throws Exception {
        almacen = new AlmacenJson(carpeta.newFolder("files"));
    }

    private static String hoy() {
        return Historial.claveDe(new Date());
    }

    private static String haceDias(int n) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -n);
        return Historial.claveDe(c.getTime());
    }

    // ---------------------------------------------------------------- el fallo que se evita

    @Test
    public void dosRutasElMismoDiaSumanEnVezDePisarse() {
        Historial h = new Historial(almacen, 1);

        h.registrarHoy(1, 8, 1, 10.0);
        h.registrarHoy(2, 5, 0, 6.5);     // cambia de ruta a media jornada

        assertEquals(13, h.totalEntregas());
        assertEquals(1, h.totalIncidencias());
        assertEquals(16.5, h.totalKm(), 0.001);
    }

    @Test
    public void abrirUnaRutaVaciaNoBorraLoYaEntregadoHoy() {
        Historial h = new Historial(almacen, 1);
        h.registrarHoy(1, 8, 1, 10.0);

        h.registrarHoy(2, 0, 0, 0);       // ruta nueva, aún sin entregas

        assertEquals(8, h.totalEntregas());
        assertEquals(8, h.entregasUltimosDias(7)[6]);
    }

    @Test
    public void volverARegistrarLaMismaRutaActualizaEnVezDeAcumular() {
        Historial h = new Historial(almacen, 1);

        h.registrarHoy(1, 3, 0, 4.0);
        h.registrarHoy(1, 9, 2, 12.0);    // la misma ruta, más avanzada

        assertEquals(9, h.totalEntregas());
        assertEquals(2, h.totalIncidencias());
        assertEquals(12.0, h.totalKm(), 0.001);
    }

    @Test
    public void soloCuentaLoCompletadoHoy() throws Exception {
        Ruta r = new Ruta(1L, "Dos días", "", "Madrid", "", "", new Date());
        for (long id = 1; id <= 4; id++) {
            r.getParadas().add(new Parada(id, "PKG-" + id, "", "", "", 40.4 + id / 100.0, -3.7, ""));
        }
        r.getParadas().get(0).marcarEntregado();
        ponerFecha(r.getParadas().get(0), System.currentTimeMillis() - 48L * 3600 * 1000);
        r.getParadas().get(1).marcarEntregado();
        r.getParadas().get(2).marcarIncidencia(TipoIncidencia.AUSENTE);
        Historial h = new Historial(almacen, 1);

        h.registrarHoy(r);

        assertEquals(1, h.entregasHoy());
        assertEquals(1, h.totalIncidencias());
        // Solo el tramo entre las dos completadas hoy, no la ruta entera
        assertEquals(1.11, h.totalKm(), 0.01);
    }

    @Test
    public void entregasHoySumaTodasLasRutasYNoAyer() {
        almacen.guardar(RepositorioRutas.carpeta(1) + "/historial.json",
                new ArrayList<>(Arrays.asList(dia(haceDias(1), 9, 0))));
        Historial h = new Historial(almacen, 1);
        h.registrarHoy(1, 8, 0, 0);
        h.registrarHoy(2, 5, 0, 0);

        assertEquals(13, h.entregasHoy());
    }

    @Test
    public void laMemoriaSeActualizaAunqueLaEscrituraEspere() {
        List<Runnable> pendientes = new ArrayList<>();
        Historial h = new Historial(almacen, 1, pendientes::add);

        h.registrarHoy(1, 3, 0, 0);

        assertEquals(3, h.entregasHoy());
        assertEquals(0, new Historial(almacen, 1).entregasHoy());
        pendientes.get(0).run();
        assertEquals(3, new Historial(almacen, 1).entregasHoy());
    }

    @Test
    public void laJornadaMigradaNoSeCuentaDosVeces() {
        almacen.guardar("historial.json", new ArrayList<>(Arrays.asList(dia(hoy(), 8, 0))));

        Historial.migrarLegado(almacen, 1, 1);
        Historial h = new Historial(almacen, 1);
        h.registrarHoy(1, 8, 0, 0);

        assertEquals(8, h.entregasHoy());
    }

    /** marcarEntregado() siempre pone la hora actual; para simular otro día hay que forzarla. */
    private static void ponerFecha(Parada p, long millis) throws Exception {
        java.lang.reflect.Field f = Parada.class.getDeclaredField("fechaEstadoMillis");
        f.setAccessible(true);
        f.setLong(p, millis);
    }

    // ---------------------------------------------------------------- suma por fecha

    @Test
    public void sumarAgrupaSoloLaFechaPedida() {
        List<DiaHistorico> dias = Arrays.asList(
                dia("2026-10-06", 4, 1),
                dia("2026-10-07", 8, 0),
                dia("2026-10-07", 5, 2),
                dia("2026-10-08", 1, 0));

        assertEquals(13, Historial.sumar(dias, "2026-10-07"));
        assertEquals(4, Historial.sumar(dias, "2026-10-06"));
        assertEquals(0, Historial.sumar(dias, "2026-01-01"));
    }

    @Test
    public void sumarAguantaListaOFechaNulas() {
        assertEquals(0, Historial.sumar(null, "2026-10-07"));
        assertEquals(0, Historial.sumar(new ArrayList<>(), null));
    }

    @Test
    public void laGraficaSemanalSumaTodasLasRutasDeCadaDia() throws Exception {
        List<DiaHistorico> previos = new ArrayList<>(Arrays.asList(
                dia(haceDias(1), 4, 0),
                dia(haceDias(1), 3, 0),
                dia(haceDias(6), 2, 0)));
        almacen.guardar(RepositorioRutas.carpeta(1) + "/historial.json", previos);

        Historial h = new Historial(almacen, 1);
        h.registrarHoy(1, 10, 0, 5.0);
        int[] semana = h.entregasUltimosDias(7);

        assertEquals(7, semana.length);
        assertEquals(2, semana[0]);     // hace 6 días
        assertEquals(7, semana[5]);     // ayer: dos rutas sumadas
        assertEquals(10, semana[6]);    // hoy
    }

    @Test
    public void lasEtiquetasDeLaSemanaTerminanEnHoy() {
        String[] e = Historial.etiquetasUltimosDias(7);

        assertEquals(7, e.length);
        assertEquals("Hoy", e[6]);
        for (int i = 0; i < 6; i++) {
            assertTrue("etiqueta vacía en " + i, e[i] != null && !e[i].isEmpty());
        }
    }

    // ---------------------------------------------------------------- separación y purga

    @Test
    public void cadaRepartidorTieneSuHistorial() {
        new Historial(almacen, 1).registrarHoy(1, 8, 0, 10.0);
        new Historial(almacen, 2).registrarHoy(1, 3, 0, 4.0);

        assertEquals(8, new Historial(almacen, 1).totalEntregas());
        assertEquals(3, new Historial(almacen, 2).totalEntregas());
        assertTrue(almacen.existe(RepositorioRutas.carpeta(1) + "/historial.json"));
        assertTrue(almacen.existe(RepositorioRutas.carpeta(2) + "/historial.json"));
    }

    @Test
    public void elHistorialSobreviveAReabrirLaApp() {
        new Historial(almacen, 1).registrarHoy(1, 8, 1, 10.0);

        Historial trasReiniciar = new Historial(almacen, 1);

        assertEquals(8, trasReiniciar.totalEntregas());
        assertEquals(1, trasReiniciar.totalIncidencias());
        assertEquals(10.0, trasReiniciar.totalKm(), 0.001);
    }

    @Test
    public void seTiranLasJornadasDemasiadoAntiguas() {
        List<DiaHistorico> previos = new ArrayList<>(Arrays.asList(
                dia(haceDias(200), 50, 0),   // fuera de los 120 días
                dia(haceDias(10), 4, 0)));
        almacen.guardar(RepositorioRutas.carpeta(1) + "/historial.json", previos);

        Historial h = new Historial(almacen, 1);
        h.registrarHoy(1, 2, 0, 1.0);        // la purga ocurre al registrar

        assertEquals(6, h.totalEntregas());
        assertEquals(6, new Historial(almacen, 1).totalEntregas());
    }

    private static DiaHistorico dia(String fecha, int entregas, int incidencias) {
        return new DiaHistorico(fecha, entregas, incidencias, 0);
    }
}
