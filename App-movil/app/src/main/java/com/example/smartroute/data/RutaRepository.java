package com.example.smartroute.data;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.smartroute.models.FichaRuta;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.RutaCalculada;
import com.example.smartroute.models.TipoIncidencia;
import com.example.smartroute.models.Usuario;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.EnrutadorOsrm;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.OptimizadorRuta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Única fuente de verdad de la ruta en memoria. Cada mutación recalcula distancias/horas,
 * publica el nuevo estado por LiveData y lo persiste en JSON en segundo plano.
 * Todos los métodos de mutación deben llamarse desde el hilo principal.
 */
public class RutaRepository {

    private final RepositorioRutas rutas;
    private final RepositorioUsuarios usuarios;
    private final Historial historial;
    private final long usuarioId;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final MutableLiveData<Ruta> rutaLive = new MutableLiveData<>();
    private final MutableLiveData<Usuario> usuarioLive = new MutableLiveData<>();
    private final MutableLiveData<RutaCalculada> trayectoLive = new MutableLiveData<>();
    private final MutableLiveData<List<FichaRuta>> rutasLive = new MutableLiveData<>();
    private final String userAgent;
    private Ruta ruta;
    private long rutaActivaId;
    @Nullable
    private String peticionEnCurso;
    /** Al cambiar de repartidor se cierra: los callbacks que lleguen tarde se descartan. */
    private volatile boolean cerrado;
    /** A quién avisar cuando acabe la optimización en marcha; null = no hay ninguna. */
    @Nullable
    private ResultadoOptimizacion esperaOrden;
    private long tokenOptimizacion;

    public RutaRepository(AlmacenJson almacen, RepositorioUsuarios usuarios, long usuarioId, String userAgent) {
        this.userAgent = userAgent;
        this.usuarios = usuarios;
        this.usuarioId = usuarioId;
        this.rutas = new RepositorioRutas(almacen, usuarioId);
        this.historial = new Historial(almacen, usuarioId, io);

        Usuario u = usuarios.buscar(usuarioId);
        if (u == null) u = DatosSemilla.usuarioDemo();
        usuarioLive.setValue(u);

        ruta = rutas.cargarActivaOCrear(u);
        rutaActivaId = ruta.getId() == null ? 1L : ruta.getId();
        rutasLive.setValue(rutas.listar());
        recalcular();
        rutaLive.setValue(ruta);
        solicitarTrayecto(null, false);
    }

    public LiveData<Ruta> getRuta() {
        return rutaLive;
    }

    public LiveData<Usuario> getUsuario() {
        return usuarioLive;
    }

    /** Trayecto por carretera (OSRM) para las paradas actuales; null hasta que llega o si falla la red. */
    public LiveData<RutaCalculada> getTrayecto() {
        return trayectoLive;
    }

    public Historial getHistorial() {
        return historial;
    }

    /** Fichas de todas las rutas del repartidor, para la pantalla "Mis rutas". */
    public LiveData<List<FichaRuta>> getRutas() {
        return rutasLive;
    }

    public long usuarioId() {
        return usuarioId;
    }

    public long rutaActivaId() {
        return rutaActivaId;
    }

    // ---- Gestión de rutas ----

    /**
     * Guarda lo que haya en memoria y pasa a trabajar sobre otra ruta.
     *
     * @return false si no se pudo leer; en ese caso sigue abierta la actual
     */
    public boolean abrirRuta(long rutaId) {
        if (rutaId == rutaActivaId) return true;
        Ruta nueva = rutas.cargar(rutaId);
        if (nueva == null) return false;
        guardarRutaSincrono();
        rutas.setRutaActivaId(rutaId);
        cambiarA(nueva);
        return true;
    }

    public FichaRuta crearRuta(String nombre, String ciudad) {
        guardarRutaSincrono();
        Ruta nueva = rutas.crear(nombre, ciudad);
        cambiarA(nueva);
        return FichaRuta.de(nueva);
    }

    public void renombrarRuta(long rutaId, String nombre) {
        if (rutaId == rutaActivaId) {
            ruta.setNombre(nombre);
            publicar();
        } else {
            rutas.renombrar(rutaId, nombre);
            publicarFichas();
        }
    }

    public void duplicarRuta(long rutaId, String sufijoCopia) {
        if (rutaId == rutaActivaId) guardarRutaSincrono();
        rutas.duplicar(rutaId, sufijoCopia);
        publicarFichas();
    }

    /** Si se borra la ruta activa, se abre otra (o se crea una vacía si no quedaba ninguna). */
    public void borrarRuta(long rutaId) {
        rutas.borrar(rutaId);
        if (rutaId == rutaActivaId) {
            cambiarA(rutas.cargarActivaOCrear(usuarioLive.getValue()));
        } else {
            publicarFichas();
        }
    }

    /** Pasa a trabajar sobre {@code nueva}, que ya es la activa en el índice. */
    private void cambiarA(Ruta nueva) {
        cancelarOptimizacion();
        ruta = nueva;
        rutaActivaId = nueva.getId();
        trayectoLive.setValue(null);   // el trayecto anterior ya no vale
        peticionEnCurso = null;
        publicar();
    }

    /**
     * Relee las fichas en el hilo de escritura, detrás de lo que hubiera pendiente: leídas desde el
     * principal saldrían todavía las antiguas.
     */
    private void publicarFichas() {
        if (cerrado) return;
        io.execute(() -> rutasLive.postValue(rutas.listar()));
    }

    public void guardarUsuario(Usuario u) {
        if (u == null) return;
        usuarios.guardar(u);
        usuarioLive.setValue(u);
    }

    /** Escribe la ruta activa sin pasar por el executor (al cambiar de ruta o cerrar sesión). */
    private void guardarRutaSincrono() {
        rutas.guardar(ruta);
    }

    /** Cierra el repositorio al cambiar de repartidor: vuelca a disco y para el hilo de escritura. */
    public void cerrar() {
        cancelarOptimizacion();
        cerrado = true;
        guardarRutaSincrono();
        io.shutdown();
        try {
            io.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public Ruta rutaActual() {
        return ruta;
    }

    // ---- Estado de paradas ----

    public void marcarEntregado(long paradaId) {
        Parada p = ruta.buscarParada(paradaId);
        if (p != null) {
            p.marcarEntregado();
            publicar();
        }
    }

    public void marcarIncidencia(long paradaId, TipoIncidencia tipo) {
        Parada p = ruta.buscarParada(paradaId);
        if (p != null) {
            p.marcarIncidencia(tipo);
            publicar();
        }
    }

    public void reiniciarParada(long paradaId) {
        Parada p = ruta.buscarParada(paradaId);
        if (p != null) {
            p.reiniciar();
            publicar();
        }
    }

    // ---- Ruta ----

    public void iniciarRuta() {
        ruta.setIniciada(true);
        publicar();
    }

    public void pararRuta() {
        ruta.setIniciada(false);
        publicar();
    }

    /** Guarda los cambios de "Edita la parada" y aplica el orden PRIMERA/ÚLTIMA si procede. */
    public void actualizarParada(Parada editada) {
        int idx = ruta.indiceDe(editada.getId());
        if (idx < 0) return;
        List<Parada> ps = ruta.getParadas();
        ps.set(idx, editada);
        if (!editada.isCompletada()) {
            if (editada.getOrden() == Parada.Orden.PRIMERA) {
                ps.remove(idx);
                ps.add(primerIndicePendiente(ps), editada);
            } else if (editada.getOrden() == Parada.Orden.ULTIMA) {
                ps.remove(idx);
                ps.add(editada);
            }
        }
        publicar();
    }

    public Parada anadirParada(String destinatario, String direccion, String zona,
                               @Nullable Double lat, @Nullable Double lng) {
        return anadirParada(destinatario, direccion, zona, lat, lng, null, null);
    }

    /** Alta de parada con los datos leídos de la etiqueta (teléfono y nº de envío incluidos). */
    public Parada anadirParada(String destinatario, String direccion, String zona,
                               @Nullable Double lat, @Nullable Double lng,
                               @Nullable String telefono, @Nullable String codigo) {
        long id = ruta.siguienteIdParada();
        Parada p = Parada.desdeEtiqueta(id, codigo, String.format(Formatos.ES, "PKG-%03d", id),
                destinatario, direccion, zona, telefono, lat, lng);
        ruta.getParadas().add(p);
        publicar();
        return p;
    }

    @Nullable
    public Parada duplicarParada(long paradaId) {
        Parada original = ruta.buscarParada(paradaId);
        if (original == null) return null;
        long id = ruta.siguienteIdParada();
        Parada copia = original.copiar(id, String.format(Formatos.ES, "PKG-%03d", id));
        ruta.getParadas().add(ruta.indiceDe(paradaId) + 1, copia);
        publicar();
        return copia;
    }

    /** Quita una parada de la ruta (p. ej. añadida por error). */
    public void eliminarParada(long paradaId) {
        int idx = ruta.indiceDe(paradaId);
        if (idx < 0) return;
        ruta.getParadas().remove(idx);
        publicar();
    }

    public void ordenarAutomaticamente(@Nullable Double lat, @Nullable Double lng) {
        List<Parada> ordenadas = DistanciaUtils.ordenarVecinoMasCercano(ruta.getParadas(), lat, lng);
        ruta.getParadas().clear();
        ruta.getParadas().addAll(ordenadas);
        publicar();
    }

    /** Abre una ruta NUEVA con las paradas de ejemplo; la que estaba abierta se queda guardada. */
    public void restaurarDemo() {
        guardarRutaSincrono();
        Ruta demo = DatosSemilla.rutaDemo();
        Ruta nueva = rutas.crear(demo.getNombre(), demo.getCiudad());
        nueva.getParadas().addAll(demo.getParadas());
        cambiarA(nueva);
    }

    // ---- Orden óptimo por carretera ----

    /** Como acabo el reordenado. Cada caso tiene su aviso: antes "nada que ordenar" se anunciaba
     * como exito por carretera, que es mentira. */
    public enum ResultadoOrden {
        /** OSRM reordeno sobre la red real de calles. */
        POR_CARRETERA,
        /** Por carretera, pero sin posicion del repartidor: puede no empezar por la parada que conviene. */
        SIN_POSICION,
        /** Sin red o con un orden incoherente: se uso la distancia en linea recta. */
        APROXIMADO,
        /** Mas paradas de las que admite OSRM por peticion: se uso la distancia en linea recta. */
        RUTA_LARGA,
        /** No se pudo calcular por carretera y se pidio conservar el orden que habia. */
        SIN_CAMBIOS,
        /** Menos de dos paradas pendientes con coordenadas: no habia nada que ordenar. */
        SIN_PARADAS,
        /** Ya habia una optimizacion en marcha. */
        EN_CURSO,
        /** Se cambio de ruta (o de repartidor) antes de terminar: no se ha tocado nada. */
        CANCELADO
    }

    /** Se llama siempre, una sola vez y en el hilo principal. */
    public interface ResultadoOptimizacion {
        void onFin(ResultadoOrden resultado);
    }

    /**
     * Busca el orden que menos tiempo de conducción suma desde {@code origen} hasta la parada final
     * (la ÚLTIMA, si hay), con los tiempos por carretera de OSRM: cuentan los sentidos únicos y los
     * giros prohibidos. Sin red, cae al orden en línea recta. Las paradas marcadas PRIMERA/ÚLTIMA se
     * respetan, y el resto se ordena a partir de la última PRIMERA.
     *
     * @param conservar true para dejar el orden actual si no se puede calcular por carretera: en plena
     *                  ruta ya viene de un cálculo bueno y la línea recta lo empeoraría
     */
    public void optimizarPorCarretera(@Nullable double[] origen, boolean conservar, ResultadoOptimizacion cb) {
        if (esperaOrden != null) {
            cb.onFin(ResultadoOrden.EN_CURSO);
            return;
        }
        List<Parada> candidatas = OptimizadorRuta.candidatas(ruta.getParadas());
        if (candidatas.size() < 2) {
            cb.onFin(ResultadoOrden.SIN_PARADAS);
            return;
        }
        final double[] ancla = OptimizadorRuta.ancla(ruta.getParadas(), origen);
        final Parada meta = OptimizadorRuta.meta(ruta.getParadas());
        if (candidatas.size() + (ancla == null ? 0 : 1) + (meta == null ? 0 : 1) > EnrutadorOsrm.MAX_PUNTOS) {
            if (conservar) {
                cb.onFin(ResultadoOrden.SIN_CAMBIOS);
                return;
            }
            // shortcut: por encima de MAX_PUNTOS solo línea recta; optimizar por lotes si hay rutas así
            List<Parada> pre = DistanciaUtils.ordenarVecinoMasCercano(candidatas,
                    ancla == null ? null : ancla[0], ancla == null ? null : ancla[1]);
            List<Parada> reordenado = OptimizadorRuta.aplicarListaOrdenada(ruta.getParadas(), candidatas, pre);
            if (reordenado != null) reemplazarParadas(reordenado);
            publicar();
            cb.onFin(ResultadoOrden.RUTA_LARGA);
            return;
        }

        esperaOrden = cb;
        final long token = ++tokenOptimizacion;
        final boolean conOrigen = ancla != null;
        final String firmaPedida = firmaOrden(candidatas, meta);
        List<double[]> waypoints = new ArrayList<>();
        if (conOrigen) waypoints.add(ancla);
        for (Parada p : candidatas) waypoints.add(new double[]{p.getLatitud(), p.getLongitud()});
        if (meta != null) waypoints.add(new double[]{meta.getLatitud(), meta.getLongitud()});

        // Red de seguridad: si OSRM no contesta, no dejamos al repartidor esperando
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable timeout = () -> {
            if (token == tokenOptimizacion) terminarSinCarretera(ancla, conservar);
        };
        main.postDelayed(timeout, 25000);

        EnrutadorOsrm.optimizar(waypoints, meta != null, userAgent, posiciones -> {
            main.removeCallbacks(timeout);
            if (token != tokenOptimizacion) return;
            // Mientras respondía pueden haberse editado, añadido o completado paradas
            List<Parada> actuales = OptimizadorRuta.resolver(ruta.getParadas(), candidatas);
            boolean vigente = posiciones != null && actuales != null
                    && firmaPedida.equals(firmaOrden(actuales, OptimizadorRuta.meta(ruta.getParadas())));
            List<Parada> nuevo = !vigente ? null
                    : OptimizadorRuta.aplicarOrden(ruta.getParadas(), actuales,
                    meta == null ? posiciones : Arrays.copyOf(posiciones, posiciones.length - 1), conOrigen);
            if (nuevo == null) {
                // Sin red, o las paradas cambiaron mientras tanto
                terminarSinCarretera(ancla, conservar);
                return;
            }
            esperaOrden = null;
            reemplazarParadas(nuevo);
            publicar();
            cb.onFin(ResultadoOrden.POR_CARRETERA);
        });
    }

    /** Lo que define el problema de orden: si cambia mientras responde la red, el resultado no vale. */
    private static String firmaOrden(List<Parada> candidatas, @Nullable Parada meta) {
        return coordenadas(candidatas) + (meta == null ? "" : "fin:" + meta.getLatitud() + "," + meta.getLongitud());
    }

    /** Cierra la optimización con el orden en línea recta, o con el que había. */
    private void terminarSinCarretera(@Nullable double[] ancla, boolean conservar) {
        ResultadoOptimizacion cb = esperaOrden;
        esperaOrden = null;
        tokenOptimizacion++;   // invalida la respuesta que llegue tarde
        if (conservar) {
            cb.onFin(ResultadoOrden.SIN_CAMBIOS);
            return;
        }
        ordenarAutomaticamente(ancla == null ? null : ancla[0], ancla == null ? null : ancla[1]);
        cb.onFin(ResultadoOrden.APROXIMADO);
    }

    /** La ruta deja de ser la que se estaba ordenando: se avisa ya y se ignora lo que responda la red. */
    private void cancelarOptimizacion() {
        if (esperaOrden == null) return;
        ResultadoOptimizacion cb = esperaOrden;
        esperaOrden = null;
        tokenOptimizacion++;
        cb.onFin(ResultadoOrden.CANCELADO);
    }

    /** Sustituye el contenido de la lista sin cambiar la instancia (la ruta la tiene referenciada). */
    private void reemplazarParadas(List<Parada> nuevas) {
        ruta.getParadas().clear();
        ruta.getParadas().addAll(nuevas);
    }

    // ---- Trayecto por carretera ----

    /** Paradas que forman el trayecto: las pendientes si la ruta está en curso, todas si no. */
    private List<Parada> paradasTrayecto() {
        List<Parada> out = new ArrayList<>();
        for (Parada p : ruta.getParadas()) {
            if (!p.tieneCoordenadas()) continue;
            if (ruta.isIniciada() && p.isCompletada()) continue;
            out.add(p);
        }
        return out;
    }

    private String firmaTrayecto(List<Parada> ps) {
        return (ruta.isIniciada() ? "N|" : "T|") + coordenadas(ps);
    }

    private static String coordenadas(List<Parada> ps) {
        StringBuilder sb = new StringBuilder();
        for (Parada p : ps) sb.append(String.format(Formatos.ES, "%.5f,%.5f;", p.getLatitud(), p.getLongitud()));
        return sb.toString();
    }

    /**
     * Pide el trayecto a OSRM si las paradas han cambiado (o siempre con {@code forzar}, p. ej. al
     * iniciar la ruta o tras un desvío). {@code origen} = {lat, lon} del repartidor; si es null se
     * usa la última posición conocida. Con la ruta iniciada el trayecto parte siempre de ahí.
     */
    public void solicitarTrayecto(@Nullable double[] origen, boolean forzar) {
        if (origen == null) origen = ubicacionActual();
        List<Parada> ps = paradasTrayecto();
        final String firma = firmaTrayecto(ps);
        RutaCalculada actual = trayectoLive.getValue();
        boolean incluirOrigen = ruta.isIniciada() && origen != null;
        if (!forzar && actual != null && firma.equals(actual.firma) && actual.desdeOrigen == incluirOrigen) return;
        // Navegando, el trazado viejo llevaría a la parada anterior: mejor ninguno hasta que llegue el nuevo
        if (ruta.isIniciada() && actual != null && !firma.equals(actual.firma)) trayectoLive.setValue(null);
        final String peticion = incluirOrigen + firma;
        if (!forzar && peticion.equals(peticionEnCurso)) return;

        List<double[]> waypoints = new ArrayList<>();
        if (incluirOrigen) waypoints.add(origen);
        for (Parada p : ps) waypoints.add(new double[]{p.getLatitud(), p.getLongitud()});
        if (waypoints.size() < 2) {
            trayectoLive.setValue(null);
            return;
        }
        peticionEnCurso = peticion;
        EnrutadorOsrm.calcular(waypoints, incluirOrigen, firma, userAgent, resultado -> {
            if (peticion.equals(peticionEnCurso)) peticionEnCurso = null;
            if (cerrado || resultado == null) return;
            if (!firma.equals(firmaTrayecto(paradasTrayecto()))) return; // llegó tarde: las paradas ya cambiaron
            trayectoLive.setValue(resultado);
            recalcular();
            rutaLive.setValue(ruta);
            guardarEnSegundoPlano();   // si no, "Mis rutas" se queda con los km en línea recta
        });
    }

    // ---- Internos ----

    private static int primerIndicePendiente(List<Parada> ps) {
        for (int i = 0; i < ps.size(); i++) if (!ps.get(i).isCompletada()) return i;
        return ps.size();
    }

    /**
     * Distancia total y horas estimadas de llegada. Si hay trayecto OSRM para estas paradas se usan
     * sus tramos (distancia y tiempo reales por carretera); si no, estimación por línea recta.
     */
    private void recalcular() {
        List<Parada> ps = ruta.getParadas();
        RutaCalculada tr = trayectoLive.getValue();
        List<Parada> psTrayecto = paradasTrayecto();
        if (tr != null && tr.firma.equals(firmaTrayecto(psTrayecto)) && recalcularConTrayecto(tr, psTrayecto)) return;

        ruta.setDistanciaTotalKm(DistanciaUtils.distanciaTotalKm(ps));

        Date ahora = new Date();
        int minutos = 0;
        Parada anterior = null;
        for (Parada p : ps) {
            if (p.isCompletada()) {
                anterior = p;
                continue;
            }
            if (anterior != null) minutos += DistanciaUtils.minutosConduccion(DistanciaUtils.kmEntre(anterior, p));
            p.setHoraEstimada(Formatos.sumarMinutos(ahora, minutos));
            minutos += p.getTiempoEnParadaMin();
            anterior = p;
        }
        ruta.setHoraFinEstimada(Formatos.sumarMinutos(ahora, minutos));
        ruta.setMinutosEstimados(minutos);
    }

    /** ETAs y distancia a partir de los tramos del trayecto. Devuelve false si no encajan con las paradas. */
    private boolean recalcularConTrayecto(RutaCalculada tr, List<Parada> ps) {
        int esperados = tr.desdeOrigen ? ps.size() : ps.size() - 1;
        if (tr.tramos.size() != Math.max(0, esperados)) return false;
        Date ahora = new Date();
        double minutos = 0;
        int tramo = 0;
        for (int i = 0; i < ps.size(); i++) {
            Parada p = ps.get(i);
            boolean tieneTramo = tr.desdeOrigen || i > 0;
            if (tieneTramo && tramo < tr.tramos.size()) minutos += tr.tramos.get(tramo++).duracionS / 60.0;
            if (!p.isCompletada()) {
                p.setHoraEstimada(Formatos.sumarMinutos(ahora, (int) Math.round(minutos)));
                minutos += p.getTiempoEnParadaMin();
            }
        }
        ruta.setDistanciaTotalKm(tr.distanciaM / 1000.0);
        ruta.setHoraFinEstimada(Formatos.sumarMinutos(ahora, (int) Math.round(minutos)));
        ruta.setMinutosEstimados((int) Math.round(minutos));
        return true;
    }

    private void publicar() {
        if (cerrado) return;
        recalcular();
        // El día de hoy queda registrado por ruta: cambiar de ruta no borra lo ya entregado
        historial.registrarHoy(ruta);
        rutaLive.setValue(ruta);
        solicitarTrayecto(null, false);
        guardarEnSegundoPlano();
    }

    private void guardarEnSegundoPlano() {
        // Ficha y JSON se sacan aquí: el hilo de escritura no puede recorrer una lista que sigue cambiando
        final FichaRuta ficha = FichaRuta.de(ruta);
        final String json = rutas.aJson(ruta);
        io.execute(() -> rutas.guardar(ficha, json));
        publicarFichas();
    }

    @Nullable
    private double[] ubicacionActual() {
        android.location.Location l = com.example.smartroute.service.UbicacionLiveData.get().getValue();
        return l == null ? null : new double[]{l.getLatitude(), l.getLongitude()};
    }
}
