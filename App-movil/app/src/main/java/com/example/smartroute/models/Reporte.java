package com.example.smartroute.models;

import com.example.smartroute.util.Formatos;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Function;

/**
 * Informe de reparto en texto plano (equivale a {@code buildReport()} del prototipo).
 * No depende de Android para poder probarse con JUnit.
 */
public class Reporte implements Serializable {

    private static final String LINEA = repetir('─', 42);

    private final String fechaTexto;
    private final int total;
    private final int entregados;
    private final int incidencias;
    private final int tasa;
    private final List<String[]> filasIncidencias = new ArrayList<>(); // codigo, destinatario, direccion, motivo, hora
    private final List<String[]> filasEntregados = new ArrayList<>();  // codigo, destinatario, direccion, hora
    private final List<String[]> filasPendientes = new ArrayList<>();  // codigo, destinatario, direccion

    private Reporte(String fechaTexto, int total, int entregados, int incidencias, int tasa) {
        this.fechaTexto = fechaTexto;
        this.total = total;
        this.entregados = entregados;
        this.incidencias = incidencias;
        this.tasa = tasa;
    }

    /** Entregadas entre completadas (0-100), o -1 si aún no se ha completado ninguna: lo pendiente no es un fallo. */
    public static int tasaExito(Ruta ruta) {
        int completadas = ruta.getEntregadas() + ruta.getIncidencias();
        return completadas == 0 ? -1 : Math.round(100f * ruta.getEntregadas() / completadas);
    }

    /**
     * @param etiquetaIncidencia resuelve el texto de cada {@link TipoIncidencia} (normalmente vía strings.xml)
     * @param fechaTexto         fecha ya formateada, p. ej. "19 de septiembre de 2026"
     */
    public static Reporte desdeRuta(Ruta ruta, Function<TipoIncidencia, String> etiquetaIncidencia, String fechaTexto) {
        Reporte r = new Reporte(fechaTexto, ruta.getTotal(), ruta.getEntregadas(), ruta.getIncidencias(), tasaExito(ruta));
        for (Parada p : ruta.paradasCon(EstadoParada.INCIDENCIA)) {
            String motivo = p.getIncidencia() == null ? "" : etiquetaIncidencia.apply(p.getIncidencia());
            r.filasIncidencias.add(new String[]{nz(p.getCodigo()), nz(p.getDestinatario()), nz(p.getDireccion()), motivo, hora(p)});
        }
        for (Parada p : ruta.paradasCon(EstadoParada.ENTREGADO)) {
            r.filasEntregados.add(new String[]{nz(p.getCodigo()), nz(p.getDestinatario()), nz(p.getDireccion()), hora(p)});
        }
        for (Parada p : ruta.paradasCon(EstadoParada.PENDIENTE)) {
            r.filasPendientes.add(new String[]{nz(p.getCodigo()), nz(p.getDestinatario()), nz(p.getDireccion())});
        }
        return r;
    }

    public String aTexto() {
        StringBuilder sb = new StringBuilder();
        sb.append("INFORME DE REPARTO — ").append(fechaTexto).append('\n');
        sb.append(LINEA).append("\n\n");
        sb.append("RESUMEN\n");
        sb.append("  Total: ").append(total).append('\n');
        sb.append("  Entregados: ").append(entregados).append('\n');
        sb.append("  Incidencias: ").append(incidencias).append('\n');
        sb.append("  Pendientes: ").append(filasPendientes.size()).append('\n');
        sb.append("  Tasa: ").append(tasa < 0 ? "—" : tasa + "%").append("\n\n");
        if (!filasIncidencias.isEmpty()) {
            sb.append("INCIDENCIAS\n").append(LINEA).append('\n');
            for (String[] f : filasIncidencias) {
                sb.append("  • ").append(f[0]).append("  ").append(f[1]).append('\n');
                sb.append("    ").append(f[2]).append('\n');
                sb.append("    Motivo: ").append(f[3]).append(f[4]).append("\n\n");
            }
        }
        sb.append("ENTREGADOS\n").append(LINEA).append('\n');
        for (String[] f : filasEntregados) {
            sb.append("  ✓ ").append(f[0]).append("  ").append(f[1]).append(" — ").append(f[2]).append(f[3]).append('\n');
        }
        if (!filasPendientes.isEmpty()) {
            sb.append("\nPENDIENTES\n").append(LINEA).append('\n');
            for (String[] f : filasPendientes) {
                sb.append("  ○ ").append(f[0]).append("  ").append(f[1]).append(" — ").append(f[2]).append('\n');
            }
        }
        return sb.toString();
    }

    public int getTotal() {
        return total;
    }

    public int getEntregados() {
        return entregados;
    }

    public int getIncidencias() {
        return incidencias;
    }

    public int getTasa() {
        return tasa;
    }

    /** " (19/9, 09:41)", con día porque una ruta puede durar más de uno; vacío en paradas antiguas sin hora guardada. */
    private static String hora(Parada p) {
        long t = p.getFechaEstadoMillis();
        return t == 0 ? "" : " (" + Formatos.fechaCorta(new Date(t)) + ")";
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String repetir(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
