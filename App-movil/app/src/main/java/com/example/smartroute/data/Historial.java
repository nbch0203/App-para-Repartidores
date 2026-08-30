package com.example.smartroute.data;

import com.example.smartroute.models.DiaHistorico;
import com.example.smartroute.models.EstadoParada;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.util.DistanciaUtils;
import com.google.gson.reflect.TypeToken;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;

/**
 * Historial de jornadas de UN repartidor. Hay una entrada por día y ruta: si el repartidor cambia
 * de ruta a media mañana, las entregas de la anterior siguen contando para el día.
 */
public class Historial {

    private static final int DIAS_MAX = 120;
    private static final SimpleDateFormat CLAVE = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private final AlmacenJson almacen;
    private final String fichero;
    /** Dónde se escribe en disco; la memoria se actualiza siempre en el hilo llamante. */
    private final Executor escritura;
    private List<DiaHistorico> dias;

    public Historial(AlmacenJson almacen, long usuarioId) {
        this(almacen, usuarioId, Runnable::run);
    }

    public Historial(AlmacenJson almacen, long usuarioId, Executor escritura) {
        this.almacen = almacen;
        this.fichero = RepositorioRutas.carpeta(usuarioId) + "/historial.json";
        this.escritura = escritura;
        this.dias = cargar();
    }

    /**
     * Pasa el historial.json de la versión de un solo repartidor al usuario indicado, a nombre de su
     * ruta: con rutaId 0 la jornada de hoy se contaría dos veces al volver a registrarla.
     */
    static void migrarLegado(AlmacenJson almacen, long usuarioId, long rutaId) {
        if (!almacen.existe("historial.json")) return;
        List<DiaHistorico> legado = almacen.leer("historial.json", new TypeToken<ArrayList<DiaHistorico>>() {
        }.getType());
        if (legado == null) legado = new ArrayList<>();
        for (DiaHistorico d : legado) d.setRutaId(rutaId);
        almacen.guardar(RepositorioRutas.carpeta(usuarioId) + "/historial.json", legado);
    }

    private List<DiaHistorico> cargar() {
        List<DiaHistorico> l = almacen.leer(fichero, new TypeToken<ArrayList<DiaHistorico>>() {
        }.getType());
        return l == null ? new ArrayList<>() : l;
    }

    private void guardar() {
        final String json = almacen.aJson(dias);
        escritura.execute(() -> almacen.escribir(fichero, json));
    }

    public static String claveDe(Date d) {
        return CLAVE.format(d);
    }

    /**
     * Registra lo completado HOY en la ruta. Una ruta puede durar varios días: lo entregado ayer ya
     * está en su jornada. Los km son los recorridos entre las paradas completadas hoy.
     */
    public void registrarHoy(Ruta ruta) {
        String hoy = claveDe(new Date());
        List<Parada> hechas = new ArrayList<>();
        int entregas = 0;
        for (Parada p : ruta.getParadas()) {
            if (!p.isCompletada() || !hoy.equals(claveDe(new Date(p.getFechaEstadoMillis())))) continue;
            hechas.add(p);
            if (p.getEstado() == EstadoParada.ENTREGADO) entregas++;
        }
        registrarHoy(ruta.getId(), entregas, hechas.size() - entregas, DistanciaUtils.distanciaTotalKm(hechas));
    }

    /** Registra (o actualiza) las cifras de hoy para esa ruta. */
    public synchronized void registrarHoy(long rutaId, int entregas, int incidencias, double km) {
        String hoy = claveDe(new Date());
        DiaHistorico dia = null;
        for (DiaHistorico d : dias) {
            if (hoy.equals(d.getFecha()) && d.getRutaId() == rutaId) {
                dia = d;
                break;
            }
        }
        if (dia == null) {
            dia = new DiaHistorico(hoy, entregas, incidencias, km);
            dia.setRutaId(rutaId);
            dias.add(dia);
        } else {
            dia.setEntregas(entregas);
            dia.setIncidencias(incidencias);
            dia.setKm(km);
        }
        purgarAntiguos();
        guardar();
    }

    /** Quita lo anterior a los últimos DIAS_MAX días (por fecha, no por número de entradas). */
    private void purgarAntiguos() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -DIAS_MAX);
        String limite = claveDe(c.getTime());
        List<DiaHistorico> vivos = new ArrayList<>(dias.size());
        for (DiaHistorico d : dias) {
            if (d.getFecha() != null && d.getFecha().compareTo(limite) >= 0) vivos.add(d);
        }
        dias = vivos;
    }

    /** Suma las entregas de todas las rutas de esa fecha. Público para poder probarlo. */
    public static int sumar(List<DiaHistorico> dias, String fecha) {
        int n = 0;
        if (dias == null || fecha == null) return 0;
        for (DiaHistorico d : dias) {
            if (fecha.equals(d.getFecha())) n += d.getEntregas();
        }
        return n;
    }

    /** Entregas de hoy sumando todas las rutas del repartidor. */
    public synchronized int entregasHoy() {
        return sumar(dias, claveDe(new Date()));
    }

    /** Entregas de los últimos n días, del más antiguo a hoy, sumando todas las rutas de cada día. */
    public synchronized int[] entregasUltimosDias(int n) {
        int[] out = new int[n];
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -(n - 1));
        for (int i = 0; i < n; i++) {
            out[i] = sumar(dias, claveDe(c.getTime()));
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    /** Etiquetas (Lun, Mar, …, Hoy) para los últimos n días. */
    public static String[] etiquetasUltimosDias(int n) {
        String[] out = new String[n];
        SimpleDateFormat dia = new SimpleDateFormat("EEE", new Locale("es", "ES"));
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -(n - 1));
        for (int i = 0; i < n; i++) {
            if (i == n - 1) {
                out[i] = "Hoy";
            } else {
                String s = dia.format(c.getTime()).replace(".", "");
                out[i] = s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
            }
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    public synchronized int totalEntregas() {
        int n = 0;
        for (DiaHistorico d : dias) n += d.getEntregas();
        return n;
    }

    public synchronized int totalIncidencias() {
        int n = 0;
        for (DiaHistorico d : dias) n += d.getIncidencias();
        return n;
    }

    public synchronized double totalKm() {
        double km = 0;
        for (DiaHistorico d : dias) km += d.getKm();
        return km;
    }
}
