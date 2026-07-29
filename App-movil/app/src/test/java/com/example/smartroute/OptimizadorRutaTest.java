package com.example.smartroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.Parada;
import com.example.smartroute.util.OptimizadorRuta;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * El reordenado es el punto donde un fallo silencioso haría desaparecer paquetes, así que se
 * comprueba sobre todo que nunca se pierde ni se duplica una parada.
 */
public class OptimizadorRutaTest {

    private static Parada p(long id, Double lat, Double lon, Parada.Orden orden, boolean entregada) {
        Parada x = new Parada(id, "PKG-" + id, "D" + id, "Dir " + id, "Zona", lat, lon, "09:00");
        x.setOrden(orden);
        if (entregada) x.marcarEntregado();
        return x;
    }

    private static Parada auto(long id) {
        return p(id, 40.0 + id / 1000.0, -3.7, Parada.Orden.AUTOMATICO, false);
    }

    @Test
    public void candidatasSoloPendientesAutomaticasConCoordenadas() {
        List<Parada> todas = Arrays.asList(
                auto(1),
                p(2, 40.1, -3.7, Parada.Orden.AUTOMATICO, true),      // entregada
                p(3, 40.1, -3.7, Parada.Orden.PRIMERA, false),        // forzada primera
                p(4, 40.1, -3.7, Parada.Orden.ULTIMA, false),         // forzada última
                p(5, null, null, Parada.Orden.AUTOMATICO, false),     // sin coordenadas
                auto(6));
        List<Parada> c = OptimizadorRuta.candidatas(todas);
        assertEquals(2, c.size());
        assertEquals(Long.valueOf(1), c.get(0).getId());
        assertEquals(Long.valueOf(6), c.get(1).getId());
    }

    @Test
    public void aplicaElOrdenDeOsrmRespetandoPrimeraYUltima() {
        Parada hecha = p(1, 40.1, -3.7, Parada.Orden.AUTOMATICO, true);
        Parada primera = p(2, 40.1, -3.7, Parada.Orden.PRIMERA, false);
        Parada a = auto(3), bb = auto(4), c = auto(5);
        Parada ultima = p(6, 40.1, -3.7, Parada.Orden.ULTIMA, false);
        List<Parada> todas = Arrays.asList(hecha, primera, a, bb, c, ultima);
        List<Parada> cands = OptimizadorRuta.candidatas(todas);   // a, bb, c

        // Con origen: waypoint 0 es el GPS; a→3, bb→1, c→2
        int[] orden = {0, 3, 1, 2};
        List<Parada> r = OptimizadorRuta.aplicarOrden(todas, cands, orden, true);

        assertNotNull(r);
        assertSame(hecha, r.get(0));     // las completadas no se tocan
        assertSame(primera, r.get(1));   // luego las forzadas al principio
        assertSame(bb, r.get(2));        // y el orden que dio OSRM
        assertSame(c, r.get(3));
        assertSame(a, r.get(4));
        assertSame(ultima, r.get(5));    // las forzadas al final, al final
    }

    @Test
    public void nuncaSePierdeNiSeDuplicaUnaParada() {
        List<Parada> todas = new ArrayList<>();
        for (long i = 1; i <= 6; i++) todas.add(auto(i));
        List<Parada> cands = OptimizadorRuta.candidatas(todas);
        int[] orden = {5, 4, 3, 2, 1, 0};   // sin origen, del revés

        List<Parada> r = OptimizadorRuta.aplicarOrden(todas, cands, orden, false);

        assertNotNull(r);
        assertEquals(todas.size(), r.size());
        for (Parada p : todas) assertTrue(contiene(r, p));
    }

    @Test
    public void ordenConIndiceRepetidoSeRechaza() {
        // Pasa de verdad: si el GPS se engancha al mismo nodo que una parada, OSRM repite índice
        List<Parada> todas = Arrays.asList(auto(1), auto(2), auto(3));
        List<Parada> cands = OptimizadorRuta.candidatas(todas);
        assertNull(OptimizadorRuta.aplicarOrden(todas, cands, new int[]{0, 1, 1}, false));
    }

    @Test
    public void ordenFueraDeRangoSeRechaza() {
        List<Parada> todas = Arrays.asList(auto(1), auto(2));
        List<Parada> cands = OptimizadorRuta.candidatas(todas);
        assertNull(OptimizadorRuta.aplicarOrden(todas, cands, new int[]{0, 9}, false));
    }

    @Test
    public void longitudIncorrectaSeRechaza() {
        List<Parada> todas = Arrays.asList(auto(1), auto(2), auto(3));
        List<Parada> cands = OptimizadorRuta.candidatas(todas);
        assertNull(OptimizadorRuta.aplicarOrden(todas, cands, new int[]{0, 1}, false));
    }

    @Test
    public void lasParadasSinCoordenadasQuedanAlFinalDelBloqueAutomatico() {
        Parada sinCoords = p(9, null, null, Parada.Orden.AUTOMATICO, false);
        Parada ultima = p(8, 40.1, -3.7, Parada.Orden.ULTIMA, false);
        List<Parada> todas = Arrays.asList(auto(1), sinCoords, auto(2), ultima);
        List<Parada> cands = OptimizadorRuta.candidatas(todas);

        List<Parada> r = OptimizadorRuta.aplicarOrden(todas, cands, new int[]{1, 0}, false);

        assertNotNull(r);
        assertEquals(4, r.size());
        assertSame(sinCoords, r.get(2));   // tras las ordenadas
        assertSame(ultima, r.get(3));      // y antes que las forzadas al final
    }

    @Test
    public void aplicarListaOrdenadaColocaLasParadasEnElOrdenDado() {
        Parada a = auto(1), bb = auto(2), c = auto(3);
        List<Parada> todas = Arrays.asList(a, bb, c);
        List<Parada> cands = OptimizadorRuta.candidatas(todas);

        List<Parada> r = OptimizadorRuta.aplicarListaOrdenada(todas, cands, Arrays.asList(c, a, bb));

        assertNotNull(r);
        assertSame(c, r.get(0));
        assertSame(a, r.get(1));
        assertSame(bb, r.get(2));
    }

    /** Editar una parada mientras responde OSRM cambia el objeto de la ruta: el cambio no se puede perder. */
    @Test
    public void resolverDevuelveLasParadasEditadasEnElOrdenPedido() {
        Parada a = auto(1), bb = auto(2);
        List<Parada> pedidas = Arrays.asList(a, bb);
        Parada editada = a.clonar();
        editada.setTelefono("600111222");

        List<Parada> r = OptimizadorRuta.resolver(Arrays.asList(bb, editada), pedidas);

        assertNotNull(r);
        assertSame(editada, r.get(0));
        assertSame(bb, r.get(1));
    }

    @Test
    public void resolverRechazaSiYaNoSonLasMismasCandidatas() {
        Parada a = auto(1), bb = auto(2);
        List<Parada> pedidas = Arrays.asList(a, bb);

        assertNull(OptimizadorRuta.resolver(Arrays.asList(a), pedidas));                    // eliminada
        assertNull(OptimizadorRuta.resolver(Arrays.asList(a, bb, auto(3)), pedidas));       // añadida
        // Una completada y otra añadida: mismo número, distintas paradas
        bb.marcarEntregado();
        assertNull(OptimizadorRuta.resolver(Arrays.asList(a, bb, auto(3)), pedidas));
    }

    @Test
    public void elAnclaEsLaUltimaPrimeraPendienteAntesQueElGps() {
        double[] gps = {41.0, -4.0};
        Parada hecha = p(1, 40.1, -3.1, Parada.Orden.PRIMERA, true);
        Parada primera = p(2, 40.2, -3.2, Parada.Orden.PRIMERA, false);
        Parada sinCoordenadas = p(3, null, null, Parada.Orden.PRIMERA, false);

        assertEquals(40.2, OptimizadorRuta.ancla(Arrays.asList(hecha, primera, sinCoordenadas, auto(4)), gps)[0], 0);
        assertSame(gps, OptimizadorRuta.ancla(Arrays.asList(hecha, auto(4)), gps));
        assertEquals(40.1, OptimizadorRuta.ancla(Arrays.asList(hecha, auto(4)), null)[0], 0);
        assertNull(OptimizadorRuta.ancla(Arrays.asList(auto(4)), null));
    }

    @Test
    public void laMetaEsLaPrimeraUltimaPendienteConCoordenadas() {
        Parada hecha = p(1, 40.1, -3.1, Parada.Orden.ULTIMA, true);
        Parada sinCoordenadas = p(2, null, null, Parada.Orden.ULTIMA, false);
        Parada fin = p(3, 40.3, -3.3, Parada.Orden.ULTIMA, false);

        assertSame(fin, OptimizadorRuta.meta(Arrays.asList(auto(4), hecha, sinCoordenadas, fin)));
        assertNull(OptimizadorRuta.meta(Arrays.asList(auto(4), hecha, sinCoordenadas)));
    }

    /** Si se salta el orden, la última parada hecha no es la última de la lista. */
    @Test
    public void sinGpsSeParteDeLaParadaMarcadaMasTarde() throws Exception {
        Parada reciente = p(1, 40.1, -3.1, Parada.Orden.AUTOMATICO, false);
        Parada antigua = p(2, 40.2, -3.2, Parada.Orden.AUTOMATICO, true);
        Thread.sleep(5);
        reciente.marcarEntregado();

        assertEquals(40.1, OptimizadorRuta.ancla(Arrays.asList(reciente, antigua, auto(4)), null)[0], 0);
    }

    private static boolean contiene(List<Parada> lista, Parada p) {
        for (Parada x : lista) if (x == p) return true;
        return false;
    }
}
