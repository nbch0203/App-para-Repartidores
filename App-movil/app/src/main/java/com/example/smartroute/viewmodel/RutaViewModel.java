package com.example.smartroute.viewmodel;

import android.app.Application;
import android.content.Intent;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.smartroute.SmartRouteApp;
import com.example.smartroute.data.Historial;
import com.example.smartroute.data.RutaRepository;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.FichaRuta;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.RutaCalculada;
import com.example.smartroute.models.TipoIncidencia;
import com.example.smartroute.models.Usuario;
import com.example.smartroute.service.GpsTrackingService;
import com.example.smartroute.service.UbicacionLiveData;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.GeocoderUtils;
import com.example.smartroute.util.UbicacionPuntual;

/**
 * Estado compartido entre todas las pantallas (equivale a los useState del componente raíz
 * DeliveryApp del prototipo). Se obtiene con {@code new ViewModelProvider(requireActivity())}.
 */
public class RutaViewModel extends AndroidViewModel {

    private final RutaRepository repo;
    private final MutableLiveData<String> filtroBusqueda = new MutableLiveData<>("");
    /** Posición del panel de paradas: uno de los STATE_* de BottomSheetBehavior. */
    private final MutableLiveData<Integer> estadoSheet =
            new MutableLiveData<>(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);

    public RutaViewModel(@NonNull Application application) {
        super(application);
        repo = ((SmartRouteApp) application).getRepositorio();
    }

    // ---- Lectura ----

    public LiveData<Ruta> getRuta() {
        return repo.getRuta();
    }

    public LiveData<Usuario> getUsuario() {
        return repo.getUsuario();
    }

    public LiveData<Location> getUbicacion() {
        return UbicacionLiveData.get();
    }

    /**
     * Centro aproximado de la zona de reparto: la media de las paradas con coordenadas o, si no hay,
     * la ciudad de la ruta. La posición solo cuenta sin ciudad: se puede preparar la ruta de Barcelona
     * estando en Madrid.
     */
    @Nullable
    public double[] centroZona() {
        double lat = 0, lon = 0;
        int n = 0;
        for (Parada p : rutaActual().getParadas()) {
            if (!p.tieneCoordenadas()) continue;
            lat += p.getLatitud();
            lon += p.getLongitud();
            n++;
        }
        if (n > 0) return new double[]{lat / n, lon / n};
        String ciudad = rutaActual().getCiudad();
        if (ciudad != null && !ciudad.trim().isEmpty()) return GeocoderUtils.centroDe(ciudad);
        Location l = UbicacionLiveData.get().getValue();
        return l == null ? null : new double[]{l.getLatitude(), l.getLongitude()};
    }

    /** @param zona zona leída de la etiqueta o null; sin ella se usa la ciudad de la ruta */
    public void buscarDireccion(String direccion, @Nullable String zona, GeocoderUtils.Callback cb) {
        GeocoderUtils.buscar(getApplication(), direccion, zona, rutaActual().getCiudad(), centroZona(), cb);
    }

    /** La única coincidencia está en otro municipio, o no se puede saber: hay que enseñarla antes. */
    public boolean esDudosa(GeocoderUtils.Resultado r, String escrita, @Nullable String zona) {
        double[] c = centroZona();
        return GeocoderUtils.esDudosa(r.direccion.getLocality(),
                c == null ? null : DistanciaUtils.kmEntre(c[0], c[1], r.lat(), r.lon()),
                escrita, zona, rutaActual().getCiudad());
    }

    /**
     * Vuelve a buscar las paradas pendientes que se añadieron sin red. Solo se sitúan solas si la
     * respuesta es única y no dudosa; las demás siguen marcadas "Sin ubicación".
     */
    public void situarPendientes() {
        long rutaId = rutaActivaId();
        for (Parada p : rutaActual().getParadas()) {
            if (p.isCompletada() || p.tieneCoordenadas()) continue;
            long id = p.getId();
            String direccion = p.getDireccion();
            String zona = p.getZona();
            if (direccion == null || direccion.isEmpty()) continue;
            buscarDireccion(direccion, zona, resultados -> {
                if (resultados.size() != 1 || rutaActivaId() != rutaId || esDudosa(resultados.get(0), direccion, zona)) return;
                Parada actual = parada(id);
                if (actual == null || actual.tieneCoordenadas() || !direccion.equals(actual.getDireccion())) return;
                GeocoderUtils.Resultado r = resultados.get(0);
                Parada situada = actual.clonar();
                situada.setLatitud(r.lat());
                situada.setLongitud(r.lon());
                if (!r.zona().isEmpty()) situada.setZona(r.zona());
                actualizarParada(situada);
            });
        }
    }

    /** Historial de jornadas (gráfica semanal y estadísticas del perfil). */
    public Historial getHistorial() {
        return repo.getHistorial();
    }

    // ---- Rutas guardadas ----

    public LiveData<java.util.List<FichaRuta>> getRutas() {
        return repo.getRutas();
    }

    public long usuarioId() {
        return repo.usuarioId();
    }

    public long rutaActivaId() {
        return repo.rutaActivaId();
    }

    @Nullable
    public Usuario usuarioActual() {
        return repo.getUsuario().getValue();
    }

    /** @return false si la ruta no se pudo cargar (se queda abierta la que había) */
    public boolean abrirRuta(long rutaId) {
        boolean abierta = repo.abrirRuta(rutaId);
        pararGpsSiNoHayRuta();
        return abierta;
    }

    public FichaRuta crearRuta(String nombre, String ciudad) {
        FichaRuta f = repo.crearRuta(nombre, ciudad);
        pararGpsSiNoHayRuta();
        return f;
    }

    public void renombrarRuta(long rutaId, String nombre) {
        repo.renombrarRuta(rutaId, nombre);
    }

    public void duplicarRuta(long rutaId, String sufijoCopia) {
        repo.duplicarRuta(rutaId, sufijoCopia);
    }

    public void borrarRuta(long rutaId) {
        repo.borrarRuta(rutaId);
        pararGpsSiNoHayRuta();
    }

    /** Se cambia de ruta desde otra pantalla: sin esto el GPS seguiría hasta volver al mapa. */
    private void pararGpsSiNoHayRuta() {
        if (!isRutaIniciada()) getApplication().stopService(new Intent(getApplication(), GpsTrackingService.class));
    }

    // ---- Orden óptimo ----

    private final MutableLiveData<Boolean> optimizando = new MutableLiveData<>(false);

    public LiveData<Boolean> getOptimizando() {
        return optimizando;
    }

    /**
     * Reordena por carretera y, al terminar, marca la ruta como iniciada. Primero se reordena para
     * que la navegación no arranque con el orden viejo.
     */
    public void optimizarYArrancar(RutaRepository.ResultadoOptimizacion cb) {
        optimizar(true, false, cb);
    }

    /** Reordena sin arrancar la ruta (opción del menú). */
    public void optimizarSolo(RutaRepository.ResultadoOptimizacion cb) {
        optimizar(false, false, cb);
    }

    /** "Optimizando" cubre también la espera del GPS, para que un segundo toque no arranque sin ordenar. */
    private void optimizar(boolean arrancar, boolean conservar, RutaRepository.ResultadoOptimizacion cb) {
        if (Boolean.TRUE.equals(optimizando.getValue())) {
            cb.onFin(RutaRepository.ResultadoOrden.EN_CURSO);
            return;
        }
        optimizando.setValue(true);
        final long rutaId = repo.rutaActivaId();
        UbicacionPuntual.pedir(getApplication(), desde -> {
            if (rutaId != repo.rutaActivaId()) { // cambió de ruta mientras se esperaba al GPS
                optimizando.setValue(false);
                repetir = false;
                cb.onFin(RutaRepository.ResultadoOrden.CANCELADO);
                return;
            }
            double[] origen = desde == null ? null : new double[]{desde.getLatitude(), desde.getLongitude()};
            repo.optimizarPorCarretera(origen, conservar, resultado -> {
                optimizando.setValue(false);
                if (arrancar && resultado != RutaRepository.ResultadoOrden.CANCELADO
                        && resultado != RutaRepository.ResultadoOrden.EN_CURSO) iniciarRuta();
                cb.onFin(desde == null && resultado == RutaRepository.ResultadoOrden.POR_CARRETERA
                        ? RutaRepository.ResultadoOrden.SIN_POSICION : resultado);
                boolean otraVez = repetir && resultado != RutaRepository.ResultadoOrden.CANCELADO;
                repetir = false;
                if (otraVez) reoptimizar();
            });
        });
    }

    /** Se marcó otra parada mientras se calculaba: ese resultado ya no vale y hay que repetir. */
    private boolean repetir;
    private final MutableLiveData<Boolean> reordenada = new MutableLiveData<>(false);

    /** true cuando el orden de lo pendiente ha cambiado solo; se apaga con {@link #avisoReordenadaVisto}. */
    public LiveData<Boolean> getReordenada() {
        return reordenada;
    }

    public void avisoReordenadaVisto() {
        reordenada.setValue(false);
    }

    /** Vuelve a ordenar lo que queda desde donde está el repartidor. Sin red se queda como estaba. */
    private void reoptimizar() {
        if (!isRutaIniciada()) return;
        if (Boolean.TRUE.equals(optimizando.getValue())) {
            repetir = true;
            return;
        }
        java.util.List<Long> antes = pendientes();
        optimizar(false, true, resultado -> {
            if (resultado != RutaRepository.ResultadoOrden.CANCELADO && !antes.equals(pendientes())) reordenada.setValue(true);
        });
    }

    private java.util.List<Long> pendientes() {
        java.util.List<Long> ids = new java.util.ArrayList<>();
        for (Parada p : rutaActual().getParadas()) if (!p.isCompletada()) ids.add(p.getId());
        return ids;
    }

    /** Un cliente no puede esperar: esa parada pasa a ser la siguiente y el resto se reordena desde ella. */
    public void irAhora(long id) {
        Parada p = parada(id);
        if (p == null) return;
        Parada primera = p.clonar();
        primera.setOrden(Parada.Orden.PRIMERA);
        repo.actualizarParada(primera);
        reoptimizar();
    }

    private void reoptimizarSiProcede() {
        if (((SmartRouteApp) getApplication()).getPreferencias().isReoptimizar()) reoptimizar();
    }

    /** Trayecto por carretera con maniobras (null hasta que responde OSRM). */
    public LiveData<RutaCalculada> getTrayecto() {
        return repo.getTrayecto();
    }

    /** Recalcula el trayecto desde la posición actual (al iniciar la ruta o tras desviarse). */
    public void reenrutar(@Nullable Location desde) {
        repo.solicitarTrayecto(desde == null ? null : new double[]{desde.getLatitude(), desde.getLongitude()}, true);
    }

    public LiveData<String> getFiltroBusqueda() {
        return filtroBusqueda;
    }

    public LiveData<Integer> getEstadoSheet() {
        return estadoSheet;
    }

    public Ruta rutaActual() {
        return repo.rutaActual();
    }

    @Nullable
    public Parada parada(long id) {
        return repo.rutaActual().buscarParada(id);
    }

    public boolean isRutaIniciada() {
        return repo.rutaActual().isIniciada();
    }

    // ---- Acciones ----

    /** Parada recién marcada, para ofrecer "Deshacer"; null cuando ya se ha avisado. */
    private final MutableLiveData<Long> ultimaMarcada = new MutableLiveData<>();

    public LiveData<Long> getUltimaMarcada() {
        return ultimaMarcada;
    }

    public void avisoMarcadaVisto() {
        ultimaMarcada.setValue(null);
    }

    public void marcarEntregado(long id) {
        repo.marcarEntregado(id);
        ultimaMarcada.setValue(id);
        reoptimizarSiProcede();
    }

    public void marcarIncidencia(long id, TipoIncidencia tipo) {
        repo.marcarIncidencia(id, tipo);
        ultimaMarcada.setValue(id);
        reoptimizarSiProcede();
    }

    public void reiniciarParada(long id) {
        repo.reiniciarParada(id);
    }

    private void iniciarRuta() {
        repo.iniciarRuta();
        setListaExpandida(false);
        reenrutar(UbicacionLiveData.get().getValue());
    }

    public void pararRuta() {
        repo.pararRuta();
    }

    public void actualizarParada(Parada p) {
        repo.actualizarParada(p);
    }

    public Parada anadirParada(String destinatario, String direccion, String zona, @Nullable Double lat, @Nullable Double lng) {
        return repo.anadirParada(destinatario, direccion, zona, lat, lng);
    }

    public Parada anadirParada(String destinatario, String direccion, String zona, @Nullable Double lat,
                               @Nullable Double lng, @Nullable String telefono, @Nullable String codigo) {
        return repo.anadirParada(destinatario, direccion, zona, lat, lng, telefono, codigo);
    }

    @Nullable
    public Parada duplicarParada(long id) {
        return repo.duplicarParada(id);
    }

    public void eliminarParada(long id) {
        repo.eliminarParada(id);
    }

    public void ordenarAutomaticamente() {
        Location l = UbicacionLiveData.get().getValue();
        if (!UbicacionPuntual.esReciente(l)) l = null;
        repo.ordenarAutomaticamente(l == null ? null : l.getLatitude(), l == null ? null : l.getLongitude());
    }

    public void restaurarDemo() {
        repo.restaurarDemo();
        pararGpsSiNoHayRuta();
    }

    public void setFiltroBusqueda(String texto) {
        filtroBusqueda.setValue(texto == null ? "" : texto);
    }

    public void setEstadoSheet(int estado) {
        if (!Integer.valueOf(estado).equals(estadoSheet.getValue())) estadoSheet.setValue(estado);
    }

    /** Atajo para el resto del código: expandir del todo o volver a la posición intermedia. */
    public void setListaExpandida(boolean expandida) {
        setEstadoSheet(expandida
                ? com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                : com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
    }
}
