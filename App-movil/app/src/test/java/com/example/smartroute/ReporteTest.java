package com.example.smartroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Reporte;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.TipoIncidencia;
import com.example.smartroute.util.Formatos;

import org.junit.Test;

import java.util.Date;

public class ReporteTest {

    private static Ruta rutaDePrueba() {
        Ruta r = new Ruta(1L, "Test", "", "Madrid", "", "", new Date());
        Parada a = new Parada(1L, "PKG-001", "Carlos Ruiz", "Calle Mayor 12", "Centro", 40.41, -3.70, "09:00");
        Parada b = new Parada(2L, "PKG-002", "Ana López", "Av. Libertad 45", "Lavapiés", 40.40, -3.70, "09:24");
        Parada c = new Parada(3L, "PKG-003", "José Martín", "C/ Rosales 8", "Arganzuela", 40.40, -3.70, "09:41");
        Parada d = new Parada(4L, "PKG-004", "María García", "Plaza España 3", "Malasaña", 40.42, -3.71, "09:52");
        a.marcarEntregado();
        b.marcarIncidencia(TipoIncidencia.AUSENTE);
        c.marcarEntregado();
        r.getParadas().add(a);
        r.getParadas().add(b);
        r.getParadas().add(c);
        r.getParadas().add(d);
        return r;
    }

    @Test
    public void contadoresYTasa() {
        Ruta r = rutaDePrueba();
        assertEquals(4, r.getTotal());
        assertEquals(2, r.getEntregadas());
        assertEquals(1, r.getIncidencias());
        assertEquals(1, r.getPendientes());
        assertEquals(67, Reporte.tasaExito(r)); // 2 de 3 completadas: la pendiente no cuenta
        assertEquals(-1, Reporte.tasaExito(new Ruta(2L, "Vacía", "", "", "", "", new Date())));
    }

    @Test
    public void informeContieneResumenEIncidencias() {
        Reporte rep = Reporte.desdeRuta(rutaDePrueba(), t -> t == TipoIncidencia.AUSENTE ? "Ausente / No contesta" : t.name(),
                "19 de septiembre de 2026");
        String texto = rep.aTexto();
        assertTrue(texto.startsWith("INFORME DE REPARTO — 19 de septiembre de 2026"));
        assertTrue(texto.contains("Total: 4"));
        assertTrue(texto.contains("Entregados: 2"));
        assertTrue(texto.contains("Incidencias: 1"));
        assertTrue(texto.contains("Tasa: 67%"));
        assertTrue(texto.contains("• PKG-002  Ana López"));
        assertTrue(texto.contains("Motivo: Ausente / No contesta"));
        assertTrue(texto.contains("✓ PKG-001  Carlos Ruiz — Calle Mayor 12"));
        assertTrue(texto.contains("Pendientes: 1"));
        assertTrue(texto.contains("○ PKG-004  María García — Plaza España 3"));
    }

    @Test
    public void informeLlevaLaHoraDeCadaCompletada() {
        Ruta r = rutaDePrueba();
        for (int i = 0; i < 2; i++) {
            Date d = new Date(r.getParadas().get(i).getFechaEstadoMillis());
            String texto = Reporte.desdeRuta(r, TipoIncidencia::name, "hoy").aTexto();
            assertTrue(texto.contains((i == 0 ? "Calle Mayor 12 (" : "Motivo: AUSENTE (") + Formatos.fechaCorta(d) + ")"));
        }
    }

    @Test
    public void informeSinIncidenciasOmiteLaSeccion() {
        Ruta r = new Ruta(1L, "Test", "", "Madrid", "", "", new Date());
        Parada a = new Parada(1L, "PKG-001", "Carlos", "Calle Mayor 12", "Centro", null, null, "09:00");
        a.marcarEntregado();
        r.getParadas().add(a);
        String texto = Reporte.desdeRuta(r, TipoIncidencia::name, "hoy").aTexto();
        assertFalse(texto.contains("INCIDENCIAS"));
        assertTrue(texto.contains("Tasa: 100%"));
    }

    @Test
    public void reiniciarParadaVuelveAPendiente() {
        Parada p = new Parada(1L, "PKG-001", "X", "Y", "Z", null, null, "09:00");
        p.marcarIncidencia(TipoIncidencia.OTRO);
        assertTrue(p.isCompletada());
        p.reiniciar();
        assertFalse(p.isCompletada());
        assertEquals(null, p.getIncidencia());
    }
}
