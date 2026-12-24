package com.example.smartroute.ui.ruta;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.smartroute.R;
import com.example.smartroute.data.RutaRepository;
import com.example.smartroute.databinding.FragmentRutaBinding;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.RutaCalculada;
import com.example.smartroute.SmartRouteApp;
import com.example.smartroute.service.GpsTrackingService;
import com.example.smartroute.service.Simulador;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.EnrutadorOsrm;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.GeocoderUtils;
import com.example.smartroute.util.MarcadorUtils;
import com.example.smartroute.util.NavegacionExterna;
import com.example.smartroute.util.UbicacionPuntual;
import com.example.smartroute.util.Navegador;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.CopyrightOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.TilesOverlay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pantalla principal: mapa + bottom sheet con la lista de paradas (RutaScreen del prototipo) y,
 * con la ruta en curso, navegación guiada como la pantalla "Navega" (ruta por calles, posición,
 * maniobra siguiente, tiempo y distancia). Mapa osmdroid + enrutador OSRM: sin API key.
 */
public class RutaFragment extends Fragment implements ParadaAdapter.Listener {

    /** Resultado que emite el popup de entrega para editar la parada con la ruta en curso. */
    public static final String ABRIR_EDICION = "abrir_edicion";
    /** Altura de la posición intermedia del panel; más baja durante la navegación. */
    private static final float RATIO_MEDIO_IDLE = 0.58f;
    private static final float RATIO_MEDIO_NAV = 0.40f;
    private static final double ZOOM_NAVEGACION = 17.0;
    /** Lo que debe caber como mínimo en ella (dp, sin la barra): asa, cabecera y una fila. */
    private static final int MEDIO_MINIMO_IDLE_DP = 248;
    private static final int MEDIO_MINIMO_NAV_DP = 185;
    private static final int MEDIO_MINIMO_VACIA_DP = 344;
    private static final long INTERVALO_REENRUTADO_MS = 20000;
    private static final long SIN_SENAL_MS = 20000;
    private static final long INTERVALO_VIGILANCIA_MS = 5000;
    private static final String ESTADO_PERMISO_PARA_INICIAR = "permisoParaIniciarRuta";
    private static final GeoPoint CENTRO_ESPANA = new GeoPoint(40.0, -3.7);

    private FragmentRutaBinding b;
    private RutaViewModel vm;
    private BottomSheetBehavior<LinearLayout> sheet;
    private ParadaAdapter adapter;
    private final Map<Long, Marker> marcadores = new HashMap<>();
    @Nullable
    private Polyline polilinea;
    @Nullable
    private Marker miPosicion;
    private boolean camaraAjustada;
    private boolean buscandoCiudad;
    @Nullable
    private Long rutaPintada;
    private boolean irAPendiente;       // al pintar la lista, desplazarla a la primera pendiente
    private boolean ignorarCambioBusqueda;

    // Navegación
    @Nullable
    private RutaCalculada trayecto;
    @Nullable
    private Location ultimaUbicacion;
    private boolean navegando;          // la ruta está en curso y la UI de navegación activa
    private boolean seguir;             // el mapa sigue la posición del repartidor
    private boolean rumboArriba = true; // rotar el mapa con el rumbo (mantener pulsado el botón de centrar para cambiar)
    private long ultimoReenrutadoMillis;
    private int desviosSeguidos;
    @Nullable
    private Parada paradaTarjeta; // la que abre la tarjeta al tocarla (Entregado / No entregado)
    private boolean permisoParaIniciarRuta = true;

    private ActivityResultLauncher<String[]> pedirPermisos;
    private ActivityResultLauncher<Intent> reconocerVoz;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            permisoParaIniciarRuta = savedInstanceState.getBoolean(ESTADO_PERMISO_PARA_INICIAR, true);
        }
        pedirPermisos = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            Boolean fina = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
            Boolean gruesa = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
            boolean ubicacion = Boolean.TRUE.equals(fina) || Boolean.TRUE.equals(gruesa);
            if (!ubicacion && !permisoParaIniciarRuta
                    && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                ofrecerAjustesDeLaApp(); // el sistema ya no vuelve a preguntar
                return;
            }
            if (!ubicacion) Toast.makeText(requireContext(), R.string.permission_location_needed, Toast.LENGTH_SHORT).show();
            if (permisoParaIniciarRuta) {
                if (ubicacion) comprobarUbicacionEIniciar();
                else iniciarRuta();
            } else if (ubicacion) {
                sincronizarGps(vm.isRutaIniciada());
                centrarSobreMi();
            }
        });
        reconocerVoz = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == android.app.Activity.RESULT_OK && r.getData() != null) {
                List<String> res = r.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (res != null && !res.isEmpty() && b != null) b.searchInput.setText(res.get(0));
            }
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(ESTADO_PERMISO_PARA_INICIAR, permisoParaIniciarRuta);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = FragmentRutaBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);
        irAPendiente = true;

        configurarMapa();
        configurarSheet();
        configurarLista();
        configurarBusqueda();
        configurarBotones();
        configurarNavegacion();

        vm.getRuta().observe(getViewLifecycleOwner(), this::render);
        vm.getFiltroBusqueda().observe(getViewLifecycleOwner(), f -> renderLista(vm.rutaActual()));
        vm.getEstadoSheet().observe(getViewLifecycleOwner(), estado -> {
            if (estado != null && sheet.getState() != estado) sheet.setState(estado);
        });
        vm.getTrayecto().observe(getViewLifecycleOwner(), t -> {
            trayecto = t;
            desviosSeguidos = 0;
            // null = petición en marcha desde la posición conocida: se reintenta pasado el intervalo
            if (t == null && ultimaUbicacion != null) ultimoReenrutadoMillis = System.currentTimeMillis();
            renderPolilinea();
            actualizarNavegacion();
        });
        vm.getUbicacion().observe(getViewLifecycleOwner(), this::renderMiPosicion);
        vm.getUltimaMarcada().observe(getViewLifecycleOwner(), this::ofrecerDeshacer);
        vm.getReordenada().observe(getViewLifecycleOwner(), si -> {
            if (!Boolean.TRUE.equals(si)) return;
            vm.avisoReordenadaVisto();
            irAPendiente = true;
            renderLista(vm.rutaActual());
            Toast.makeText(requireContext(), R.string.route_reoptimized, Toast.LENGTH_SHORT).show();
        });
        vm.getOptimizando().observe(getViewLifecycleOwner(), on -> {
            if (b == null) return;
            boolean calculando = Boolean.TRUE.equals(on);
            b.progresoOptimizando.setVisibility(calculando ? View.VISIBLE : View.GONE);
            b.btnStart.setEnabled(!calculando);
            b.btnStart.setText(calculando ? R.string.optimizing : R.string.start_route);
        });
    }

    /** Al haber red (también al volver a la pantalla con ella) se sitúan las paradas añadidas sin conexión. */
    private final ConnectivityManager.NetworkCallback alHaberRed = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(@NonNull Network red) {
            // Llega en otro hilo y antes de que la red resuelva nombres
            principal.postDelayed(situarPendientes, 2000);
        }
    };
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final Runnable situarPendientes = () -> {
        if (b != null) vm.situarPendientes();
    };

    @Override
    public void onStart() {
        super.onStart();
        requireContext().getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(alHaberRed);
    }

    @Override
    public void onStop() {
        requireContext().getSystemService(ConnectivityManager.class).unregisterNetworkCallback(alHaberRed);
        principal.removeCallbacks(situarPendientes);
        super.onStop();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (b == null) return;
        b.map.onResume();
        // El permiso puede haberse concedido en Ajustes con la ruta ya en curso
        if (vm.isRutaIniciada()) sincronizarGps(true);
        vigilarGps.run();
    }

    /** Si deja de haber lecturas nadie avisa: se revisa cada pocos segundos para no mostrar indicaciones viejas. */
    private final Runnable vigilarGps = new Runnable() {
        @Override
        public void run() {
            if (b == null) return;
            actualizarNavegacion();
            b.navCard.postDelayed(this, INTERVALO_VIGILANCIA_MS);
        }
    };

    @Override
    public void onPause() {
        if (b != null) {
            b.navCard.removeCallbacks(vigilarGps);
            b.map.onPause();
        }
        super.onPause();
    }

    // ---------------------------------------------------------------- Mapa

    @SuppressLint("ClickableViewAccessibility")
    private void configurarMapa() {
        MapView mapa = b.map;
        boolean oscuro = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        // Tiles estándar de OpenStreetMap (sin API key). Se escalan a la densidad de pantalla para que el texto sea legible.
        mapa.setTileSource(TileSourceFactory.MAPNIK);
        mapa.setTilesScaledToDpi(true);
        mapa.setMultiTouchControls(true);
        mapa.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        mapa.setHorizontalMapRepetitionEnabled(false);
        mapa.setVerticalMapRepetitionEnabled(false);
        mapa.setMinZoomLevel(3.0);
        mapa.setMaxZoomLevel(19.0);
        int fondo = ContextCompat.getColor(requireContext(), R.color.bg_map);
        TilesOverlay tiles = mapa.getOverlayManager().getTilesOverlay();
        tiles.setLoadingBackgroundColor(fondo);
        tiles.setLoadingLineColor(fondo);
        tiles.setColorFilter(filtroTiles(oscuro));
        mapa.setBackgroundColor(fondo);

        polilinea = new Polyline(mapa);
        Paint trazo = polilinea.getOutlinePaint();
        trazo.setColor(ContextCompat.getColor(requireContext(), R.color.primary));
        trazo.setStrokeWidth(5f * getResources().getDisplayMetrics().density);
        trazo.setStrokeCap(Paint.Cap.ROUND);
        trazo.setStrokeJoin(Paint.Join.ROUND);
        polilinea.setInfoWindow(null);
        polilinea.setOnClickListener((p, mv, pos) -> false);
        mapa.getOverlays().add(polilinea);

        CopyrightOverlay copyright = new CopyrightOverlay(requireContext());
        copyright.setTextSize(9);
        mapa.getOverlays().add(copyright);

        // Al tocar el mapa durante la navegación se deja de seguir la posición (como Google Maps)
        mapa.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && seguir) {
                seguir = false;
                actualizarFab();
            }
            return false;
        });

        // Encuadrar la ruta cada vez que cambie el tamaño del mapa (primer layout y ajuste al sheet)
        mapa.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            if ((bt - t) != (ob - ot) || (r - l) != (or - ol)) {
                camaraAjustada = false;
                v.post(() -> {
                    Ruta ruta = vm == null ? null : vm.getRuta().getValue();
                    if (ruta != null && b != null) ajustarCamara(ruta);
                });
            }
        });
    }

    /**
     * Acerca los tiles de OSM al estilo plano del prototipo: en claro se desaturan un poco;
     * en oscuro se invierten y desaturan (fondo gris oscuro, calles claras), como el mapa DARK del diseño.
     */
    private static ColorMatrixColorFilter filtroTiles(boolean oscuro) {
        ColorMatrix m = new ColorMatrix();
        if (oscuro) {
            ColorMatrix invertir = new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0});
            ColorMatrix desaturar = new ColorMatrix();
            desaturar.setSaturation(0.15f);
            ColorMatrix oscurecer = new ColorMatrix(new float[]{
                    0.85f, 0, 0, 0, 0,
                    0, 0.85f, 0, 0, 8,
                    0, 0, 0.85f, 0, 20,
                    0, 0, 0, 1, 0});
            m.postConcat(invertir);
            m.postConcat(desaturar);
            m.postConcat(oscurecer);
        } else {
            m.setSaturation(0.55f);
        }
        return new ColorMatrixColorFilter(m);
    }

    /** El mapa ocupa solo la franja visible sobre el sheet contraído (+ radio de las esquinas). */
    private void ajustarAltoMapa(int altoCoordinator, int peek) {
        ViewGroup.LayoutParams lp = b.map.getLayoutParams();
        int nuevo = altoCoordinator - peek + MarcadorUtils.dp(requireContext(), 24);
        if (lp.height != nuevo) {
            lp.height = nuevo;
            b.map.setLayoutParams(lp);
        }
        // El botón de centrar queda justo encima del sheet
        ViewGroup.MarginLayoutParams fab = (ViewGroup.MarginLayoutParams) b.btnRecentrar.getLayoutParams();
        fab.topMargin = altoCoordinator - peek - MarcadorUtils.dp(requireContext(), 48 + 12);
        b.btnRecentrar.setLayoutParams(fab);
        // Si no cabe entero entre la tarjeta de navegación y el panel, se oculta en vez de quedar tapado
        int minimo = navegando ? b.navCard.getBottom() : MarcadorUtils.dp(requireContext(), 12);
        b.btnRecentrar.setVisibility(fab.topMargin >= minimo ? View.VISIBLE : View.INVISIBLE);
    }

    private void ajustarCamara(Ruta ruta) {
        if (b == null || b.map.getWidth() == 0 || b.map.getHeight() == 0) return;
        if (seguir && ultimaUbicacion != null) { // manda la posición, no el encuadre global
            centrarEnMi(false);
            camaraAjustada = true;
            return;
        }
        if (navegando && !seguir) {   // el repartidor movió el mapa a mano: mover el panel no reencuadra
            camaraAjustada = true;
            return;
        }
        List<GeoPoint> puntos = new ArrayList<>();
        for (Parada p : paradasDelTrayecto(ruta)) puntos.add(new GeoPoint(p.getLatitud(), p.getLongitud()));
        if (puntos.isEmpty()) {
            encuadrarSinParadas(ruta); // camaraAjustada sigue a false: la primera parada reencuadra
            return;
        }
        if (puntos.size() == 1) {
            b.map.getController().setZoom(15.0);
            b.map.getController().setCenter(puntos.get(0));
        } else {
            BoundingBox box = BoundingBox.fromGeoPoints(puntos);
            b.map.zoomToBoundingBox(box, false, MarcadorUtils.dp(requireContext(), 40));
        }
        camaraAjustada = true;
    }

    /** Sin paradas que encuadrar: la última posición, la ciudad de la ruta o, si no se sabe nada, España. */
    private void encuadrarSinParadas(Ruta ruta) {
        String ciudad = ruta.getCiudad() == null ? "" : ruta.getCiudad().trim();
        double[] c = ultimaUbicacion != null
                ? new double[]{ultimaUbicacion.getLatitude(), ultimaUbicacion.getLongitude()} : GeocoderUtils.centroDe(ciudad);
        b.map.getController().setZoom(c == null ? 6.0 : 13.0);
        b.map.getController().setCenter(c == null ? CENTRO_ESPANA : new GeoPoint(c[0], c[1]));
        if (c != null || ciudad.isEmpty() || buscandoCiudad) return;
        buscandoCiudad = true;
        GeocoderUtils.situarCiudad(requireContext(), ciudad, () -> {
            buscandoCiudad = false;
            // Sin red no hay centro: se reintenta en el próximo encuadre
            if (b != null && !camaraAjustada && GeocoderUtils.centroDe(ciudad) != null) ajustarCamara(vm.rutaActual());
        });
    }

    /** Paradas con coordenadas que forman el trayecto: pendientes si la ruta está en curso, todas si no. */
    private static List<Parada> paradasDelTrayecto(Ruta ruta) {
        List<Parada> out = new ArrayList<>();
        for (Parada p : ruta.getParadas()) {
            if (!p.tieneCoordenadas()) continue;
            if (ruta.isIniciada() && p.isCompletada()) continue;
            out.add(p);
        }
        return out;
    }

    private void renderMapa(Ruta ruta) {
        if (b == null) return;
        MapView mapa = b.map;
        List<Parada> ps = ruta.getParadas();
        Parada actual = ruta.primeraPendiente();
        List<Long> vivos = new ArrayList<>();
        for (int i = 0; i < ps.size(); i++) {
            Parada p = ps.get(i);
            if (!p.tieneCoordenadas() || p.getId() == null) continue;
            GeoPoint pos = new GeoPoint(p.getLatitud(), p.getLongitud());
            vivos.add(p.getId());
            boolean esActual = actual != null && actual.getId() != null && actual.getId().equals(p.getId());
            Marker m = marcadores.get(p.getId());
            if (m == null) {
                m = new Marker(mapa);
                m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
                m.setInfoWindow(null);
                final long id = p.getId();
                m.setOnMarkerClickListener((marker, mv) -> {
                    onParadaClick(id);
                    return true;
                });
                mapa.getOverlays().add(m);
                marcadores.put(p.getId(), m);
            }
            m.setPosition(pos);
            m.setIcon(new BitmapDrawable(getResources(), MarcadorUtils.bitmapPin(requireContext(), i, p.getEstado(), esActual)));
        }
        // Eliminar marcadores de paradas que ya no existen
        for (Map.Entry<Long, Marker> e : new ArrayList<>(marcadores.entrySet())) {
            if (!vivos.contains(e.getKey())) {
                mapa.getOverlays().remove(e.getValue());
                marcadores.remove(e.getKey());
            }
        }
        // El punto de posición propia siempre por encima de los pines
        if (miPosicion != null) {
            mapa.getOverlays().remove(miPosicion);
            mapa.getOverlays().add(miPosicion);
        }
        renderPolilinea();
        if (!camaraAjustada) ajustarCamara(ruta);
        mapa.invalidate();
    }

    /** Ruta por carretera si OSRM ha respondido; si no, líneas rectas entre paradas. */
    private void renderPolilinea() {
        if (b == null || polilinea == null) return;
        List<GeoPoint> puntos = new ArrayList<>();
        if (trayecto != null) {
            for (int i = 0; i < trayecto.numPuntos(); i++) puntos.add(new GeoPoint(trayecto.lats[i], trayecto.lons[i]));
        } else {
            Ruta ruta = vm.rutaActual();
            if (ruta.isIniciada() && ultimaUbicacion != null) {
                puntos.add(new GeoPoint(ultimaUbicacion.getLatitude(), ultimaUbicacion.getLongitude()));
            }
            for (Parada p : paradasDelTrayecto(ruta)) puntos.add(new GeoPoint(p.getLatitud(), p.getLongitud()));
        }
        polilinea.setPoints(puntos);
        b.map.invalidate();
    }

    // ---------------------------------------------------------------- Navegación

    private void configurarNavegacion() {
        b.btnRecentrar.setOnClickListener(v -> centrarSobreMi());
        // Mantener pulsado: alterna "rumbo arriba" / "norte arriba"
        b.btnRecentrar.setOnLongClickListener(v -> {
            rumboArriba = !rumboArriba;
            if (!rumboArriba) b.map.setMapOrientation(0f);
            centrarEnMi(false);
            return true;
        });
        b.navCard.setOnClickListener(v -> {
            Parada siguiente = vm.rutaActual().primeraPendiente();
            if (siguiente == null) {
                vm.pararRuta();
            } else if (paradaTarjeta != null) {
                abrirAcciones(paradaTarjeta.getId());
            } else {
                centrarSobreMi();
            }
        });
    }

    /**
     * Botón "centrar en mí" (como el de Google Maps): funciona con la ruta parada o en curso.
     * Si no hay posición reciente, pide el permiso y una lectura puntual.
     */
    private void centrarSobreMi() {
        seguir = true;
        actualizarFab();
        // Con la ruta en curso el servicio la mantiene al día; parada, puede ser de hace horas
        boolean hayPermiso = UbicacionPuntual.hayPermiso(requireContext());
        if (hayPermiso && !ubicacionApagada() && ultimaUbicacion != null
                && (navegando || UbicacionPuntual.esReciente(ultimaUbicacion))) {
            centrarEnMi(true);
            return;
        }
        if (!hayPermiso) {
            pedirPermisosUbicacion(false);
            return;
        }
        if (ubicacionApagada()) {
            ofrecerActivarUbicacion(R.string.cancel, null);
            return;
        }
        Toast.makeText(requireContext(), R.string.nav_waiting_gps, Toast.LENGTH_SHORT).show();
        UbicacionPuntual.pedir(requireContext(), loc -> {
            if (b == null) return;
            if (loc == null) {
                Toast.makeText(requireContext(), R.string.nav_no_position, Toast.LENGTH_SHORT).show();
                return;
            }
            ultimaUbicacion = loc;
            centrarEnMi(true);
        });
    }

    private void centrarEnMi(boolean animar) {
        if (b == null || ultimaUbicacion == null) {
            if (b != null) Toast.makeText(requireContext(), R.string.nav_waiting_gps, Toast.LENGTH_SHORT).show();
            return;
        }
        GeoPoint gp = new GeoPoint(ultimaUbicacion.getLatitude(), ultimaUbicacion.getLongitude());
        if (b.map.getZoomLevelDouble() < ZOOM_NAVEGACION - 1) b.map.getController().setZoom(ZOOM_NAVEGACION);
        if (animar) b.map.getController().animateTo(gp);
        else b.map.getController().setCenter(gp);
        if (rumboArriba && ultimaUbicacion.hasBearing()) b.map.setMapOrientation(-ultimaUbicacion.getBearing());
    }

    /** El botón está siempre disponible; el icono indica si el mapa está centrado en la posición. */
    private void actualizarFab() {
        if (b == null) return;
        b.btnRecentrar.setImageResource(seguir && ultimaUbicacion != null
                ? R.drawable.ic_locate_fixed : R.drawable.ic_locate);
    }

    private void renderMiPosicion(@Nullable Location loc) {
        if (b == null || loc == null) return;
        ultimaUbicacion = loc;
        GeoPoint gp = new GeoPoint(loc.getLatitude(), loc.getLongitude());
        boolean conRumbo = loc.hasBearing() && loc.hasSpeed() && loc.getSpeed() > 1.0f;
        if (miPosicion == null) {
            miPosicion = new Marker(b.map);
            miPosicion.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            miPosicion.setInfoWindow(null);
            miPosicion.setOnMarkerClickListener((m, mv) -> false); // el toque es para la parada de debajo
            b.map.getOverlays().add(miPosicion);
        }
        miPosicion.setPosition(gp);
        miPosicion.setIcon(new BitmapDrawable(getResources(),
                conRumbo ? MarcadorUtils.bitmapFlecha(requireContext()) : MarcadorUtils.bitmapMiPosicion(requireContext())));
        miPosicion.setFlat(conRumbo);
        miPosicion.setRotation(conRumbo ? -loc.getBearing() : 0f);

        if (seguir) {
            if (navegando && b.map.getZoomLevelDouble() < ZOOM_NAVEGACION - 1) {
                b.map.getController().setZoom(ZOOM_NAVEGACION);
            }
            b.map.getController().animateTo(gp);
            if (navegando && rumboArriba && conRumbo) b.map.setMapOrientation(-loc.getBearing());
        }
        actualizarFab();
        if (trayecto == null) renderPolilinea();
        revisarTrayecto(loc);
        actualizarNavegacion();
        b.map.invalidate();
    }

    /** Con cada lectura del GPS: pide el trayecto si falta (sin red) o tras dos lecturas fuera de él. */
    private void revisarTrayecto(Location loc) {
        Parada siguiente = vm.rutaActual().primeraPendiente();
        if (!navegando || siguiente == null || !siguiente.tieneCoordenadas()) return;
        boolean falta = trayecto == null || !trayecto.desdeOrigen;
        if (!falta) {
            // Una lectura imprecisa no demuestra que se haya desviado
            if (loc.hasAccuracy() && loc.getAccuracy() > Navegador.DESVIO_M) return;
            boolean fuera = Navegador.evaluar(trayecto, loc.getLatitude(), loc.getLongitude(), 0).fueraDeRuta;
            desviosSeguidos = fuera ? desviosSeguidos + 1 : 0;
            if (desviosSeguidos < 2) return;
        }
        long ahora = System.currentTimeMillis();
        if (ahora - ultimoReenrutadoMillis <= INTERVALO_REENRUTADO_MS) return;
        ultimoReenrutadoMillis = ahora;
        desviosSeguidos = 0;
        vm.reenrutar(loc);
        if (!falta) Toast.makeText(requireContext(), R.string.nav_rerouting, Toast.LENGTH_SHORT).show();
    }

    /** Tarjeta de maniobra + banner "Siguiente: 0.49 km · 12 min · llega 09:41". */
    private void actualizarNavegacion() {
        if (b == null) return;
        actualizarTarjeta();
        // En la parada se marca la entrega; de camino, el mismo botón lleva a ella
        b.btnNext.setText(paradaTarjeta != null ? R.string.mark_delivery : R.string.next_stop);
        b.btnNext.setIconResource(paradaTarjeta != null ? R.drawable.ic_package_check : R.drawable.ic_navigation);
    }

    private void actualizarTarjeta() {
        paradaTarjeta = null;
        if (!navegando) {
            b.navCard.setVisibility(View.GONE);
            return;
        }
        b.navCard.setVisibility(View.VISIBLE);
        b.navDespues.setVisibility(View.GONE);
        Parada siguiente = vm.rutaActual().primeraPendiente();
        if (siguiente == null) {
            mostrarManiobra(R.drawable.ic_flag, getString(R.string.nav_tap_to_finish), getString(R.string.no_stops_pending));
            b.bannerTexto.setText(R.string.no_stops_pending);
            return;
        }
        if (!siguiente.tieneCoordenadas()) {
            paradaTarjeta = siguiente;
            mostrarManiobra(R.drawable.ic_flag, getString(R.string.nav_stop_without_coords), siguiente.getDireccion());
            b.bannerTexto.setText(R.string.route_active_banner);
            return;
        }
        String problema = problemaGps();
        if (problema != null) {
            mostrarManiobra(R.drawable.ic_locate, problema, siguiente.getDireccion());
            b.bannerTexto.setText(R.string.route_active_banner);
            return;
        }
        double lat = ultimaUbicacion.getLatitude(), lon = ultimaUbicacion.getLongitude();
        // El trayecto sale de la posición y solo lleva pendientes: el tramo 0 acaba en la siguiente parada
        Navegador.Estado e = trayecto == null || !trayecto.desdeOrigen ? null : Navegador.evaluar(trayecto, lat, lon, 0);
        if (Navegador.junto(lat, lon, siguiente.getLatitud(), siguiente.getLongitud()) || (e != null && e.llegado)) {
            // Antes que la falta de señal: dentro del portal no hay GPS y es cuando se marca la entrega
            mostrarLlegada(siguiente);
            b.bannerTexto.setText(getString(R.string.nav_arrived, siguiente.getDireccion()));
            return;
        }
        Parada otra = paradoEnOtra(lat, lon);
        if (otra != null) {
            mostrarLlegada(otra);
            b.bannerTexto.setText(getString(R.string.nav_arrived, otra.getDireccion()));
            return;
        }
        if (UbicacionPuntual.edadMs(ultimaUbicacion) > SIN_SENAL_MS) {
            mostrarManiobra(R.drawable.ic_locate, getString(R.string.nav_no_signal), siguiente.getDireccion());
            b.bannerTexto.setText(R.string.route_active_banner);
            return;
        }
        if (e == null) {
            // Sin ruta por carretera desde aquí (todavía o por falta de red): al menos, la distancia
            double metros = DistanciaUtils.kmEntre(lat, lon, siguiente.getLatitud(), siguiente.getLongitud()) * 1000;
            mostrarManiobra(R.drawable.ic_navigation, Navegador.formatoDistancia(metros), siguiente.getDireccion());
            b.bannerTexto.setText(R.string.nav_calculating);
            return;
        }
        if (e.siguientePaso != null) {
            mostrarManiobra(iconoManiobra(e.siguientePaso), Navegador.formatoDistancia(e.distanciaAPasoM), Navegador.instruccion(e.siguientePaso));
            RutaCalculada.Paso despues = pasoDespuesDe(trayecto, e.tramo, e.siguientePaso);
            if (despues != null && e.distanciaAPasoM < 400) {
                b.navDespues.setText(getString(R.string.nav_then, Navegador.instruccion(despues)));
                b.navDespues.setVisibility(View.VISIBLE);
            }
        }
        b.bannerTexto.setText(getString(R.string.nav_next_stop_info, Navegador.formatoDistancia(e.restanteTramoM),
                e.restanteTramoMin, Formatos.sumarMinutos(new Date(), e.restanteTramoMin)));
    }

    /** Parada pendiente en la que se ha detenido sin ser la que toca; pasar por delante no cuenta. */
    @Nullable
    private Parada paradoEnOtra(double lat, double lon) {
        if (ultimaUbicacion.getSpeed() > 1) return null;
        for (Parada p : vm.rutaActual().getParadas()) {
            if (!p.isCompletada() && p.tieneCoordenadas()
                    && Navegador.junto(lat, lon, p.getLatitud(), p.getLongitud())) return p;
        }
        return null;
    }

    /** Por qué no puede haber posición, para no decir "esperando" cuando no va a llegar nunca; null = todo bien. */
    @Nullable
    private String problemaGps() {
        if (!UbicacionPuntual.hayPermiso(requireContext())) return getString(R.string.nav_no_permission);
        if (ubicacionApagada()) return getString(R.string.nav_location_off);
        return ultimaUbicacion == null ? getString(R.string.nav_waiting_gps) : null;
    }

    private void mostrarLlegada(Parada p) {
        paradaTarjeta = p;
        mostrarManiobra(R.drawable.ic_flag, getString(R.string.nav_tap_to_confirm), getString(R.string.nav_arrived, p.getDireccion()));
    }

    private void mostrarManiobra(int icono, String distancia, String instruccion) {
        b.navIcono.setImageResource(icono);
        b.navDistancia.setText(distancia);
        b.navDistancia.setVisibility(distancia.isEmpty() ? View.GONE : View.VISIBLE);
        b.navInstruccion.setText(instruccion);
    }

    @Nullable
    private static RutaCalculada.Paso pasoDespuesDe(RutaCalculada t, int tramo, RutaCalculada.Paso paso) {
        if (tramo >= t.tramos.size()) return null;
        List<RutaCalculada.Paso> pasos = t.tramos.get(tramo).pasos;
        int i = pasos.indexOf(paso);
        return i >= 0 && i + 1 < pasos.size() ? pasos.get(i + 1) : null;
    }

    private static int iconoManiobra(RutaCalculada.Paso p) {
        String mod = p.modificador == null ? "" : p.modificador;
        if (p.esLlegada()) return R.drawable.ic_flag;
        if (p.tipo.contains("roundabout") || p.tipo.contains("rotary")) return R.drawable.ic_roundabout;
        if (mod.contains("uturn")) return R.drawable.ic_uturn;
        if (mod.contains("slight left")) return R.drawable.ic_slight_left;
        if (mod.contains("slight right")) return R.drawable.ic_slight_right;
        if (mod.contains("left")) return R.drawable.ic_turn_left;
        if (mod.contains("right")) return R.drawable.ic_turn_right;
        return R.drawable.ic_straight;
    }

    // ---------------------------------------------------------------- Sheet

    /** Altura del panel recogido: solo el asa, para que se vea el mapa entero. */
    private int peekPx() {
        return MarcadorUtils.dp(requireContext(), 48);
    }

    /** En pantallas pequeñas el porcentaje no basta: la posición intermedia crece hasta que cabe lo mínimo. */
    private float ratioMedio() {
        boolean iniciada = vm.isRutaIniciada();
        float base = iniciada ? RATIO_MEDIO_NAV : RATIO_MEDIO_IDLE;
        int alto = b == null ? 0 : b.coordinator.getHeight();
        if (alto <= 0) return base;
        int dp = iniciada ? MEDIO_MINIMO_NAV_DP : vm.rutaActual().getTotal() == 0 ? MEDIO_MINIMO_VACIA_DP : MEDIO_MINIMO_IDLE_DP;
        float minimo = (MarcadorUtils.dp(requireContext(), dp) + b.bottomBar.getHeight()) / (float) alto;
        return Math.max(base, Math.min(0.75f, minimo));
    }

    /** Píxeles del panel visibles en cada uno de los tres estados. */
    private int alturaVisible(int estado) {
        int alto = b == null ? 0 : b.coordinator.getHeight();
        if (estado == BottomSheetBehavior.STATE_EXPANDED) {
            return alto - margenExpandido();
        }
        if (estado == BottomSheetBehavior.STATE_HALF_EXPANDED) return Math.round(alto * ratioMedio());
        return peekPx();
    }

    /** Hueco que deja arriba el panel expandido: el justo para no tapar la maniobra. */
    private int margenExpandido() {
        int minimo = getResources().getDimensionPixelSize(R.dimen.sheet_expanded_offset);
        return b.navCard.getVisibility() != View.VISIBLE ? minimo
                : Math.max(minimo, b.navCard.getBottom() + MarcadorUtils.dp(requireContext(), 8));
    }

    /** Fija las tres posiciones y recalcula lo que depende de la altura visible. */
    private void configurarAlturas() {
        if (b == null || b.coordinator.getHeight() == 0) return;
        sheet.setExpandedOffset(margenExpandido());
        b.sheet.setPadding(0, 0, 0, margenExpandido()); // lo que el panel baja quedaría fuera de la pantalla
        if (sheet.getPeekHeight() != peekPx()) sheet.setPeekHeight(peekPx(), true);
        sheet.setHalfExpandedRatio(ratioMedio());
        aplicarEstado(vm.getEstadoSheet().getValue()); // no el del panel: puede estar en movimiento
    }

    private void aplicarEstado(int estado) {
        if (b == null) return;
        // Navegando, a media altura el sitio es para la siguiente parada; el buscador sale al expandir
        String filtro = vm.getFiltroBusqueda().getValue();
        boolean compacto = navegando && estado != BottomSheetBehavior.STATE_EXPANDED && (filtro == null || filtro.isEmpty());
        if (compacto && b.searchInput.hasFocus()) ocultarTeclado();
        b.searchBar.setVisibility(compacto ? View.GONE : View.VISIBLE);
        b.routeCity.setVisibility(compacto ? View.GONE : View.VISIBLE);
        b.routeMeta.setVisibility(compacto || vm.rutaActual().getTotal() == 0 ? View.GONE : View.VISIBLE);
        int visible = alturaVisible(estado);
        ajustarAltoMapa(b.coordinator.getHeight(), visible);
        ajustarPaddingLista(visible);
        actualizarChevron(estado);
    }

    /** Toque en el asa: recogido → medio → expandido → medio. */
    private static int siguienteEstado(int actual) {
        if (actual == BottomSheetBehavior.STATE_COLLAPSED) return BottomSheetBehavior.STATE_HALF_EXPANDED;
        if (actual == BottomSheetBehavior.STATE_HALF_EXPANDED) return BottomSheetBehavior.STATE_EXPANDED;
        return BottomSheetBehavior.STATE_HALF_EXPANDED;
    }

    private void configurarSheet() {
        sheet = BottomSheetBehavior.from(b.sheet);
        sheet.setHideable(false);
        sheet.setFitToContents(false);
        sheet.setSkipCollapsed(false);
        sheet.setGestureInsetBottomIgnored(true); // debajo está la barra de pestañas, no el borde de la pantalla
        // La altura cambia después del primer layout (barra de estado, teclado): hay que recalcular todo
        View.OnLayoutChangeListener alCambiarAlto = (v, l, t, r, bt, ol, ot, or, ob) -> {
            if ((bt - t) != (ob - ot)) v.post(this::configurarAlturas);
        };
        b.coordinator.addOnLayoutChangeListener(alCambiarAlto);
        b.bottomBar.addOnLayoutChangeListener(alCambiarAlto);
        b.navCard.addOnLayoutChangeListener(alCambiarAlto);
        sheet.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_DRAGGING
                        || newState == BottomSheetBehavior.STATE_SETTLING) return;
                vm.setEstadoSheet(newState);
                aplicarEstado(newState);
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                if (b == null) return;
                // La barra de acciones aparece entre la posición recogida y la intermedia
                int recogido = peekPx();
                int expandido = alturaVisible(BottomSheetBehavior.STATE_EXPANDED);
                int medio = alturaVisible(BottomSheetBehavior.STATE_HALF_EXPANDED);
                float offsetMedio = (medio - recogido) / (float) Math.max(1, expandido - recogido);
                mostrarBarraInferior(Math.max(0f, Math.min(1f, slideOffset / Math.max(0.01f, offsetMedio))));
            }
        });
        b.sheetHandle.setOnClickListener(v -> vm.setEstadoSheet(siguienteEstado(sheet.getState())));
    }

    private void actualizarChevron(int state) {
        if (b == null) return;
        boolean expandido = state == BottomSheetBehavior.STATE_EXPANDED;
        b.handleChevron.setImageResource(expandido ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_up);
        mostrarBarraInferior(state == BottomSheetBehavior.STATE_COLLAPSED ? 0f : 1f);
    }

    /** La barra inferior se oculta de verdad: con alpha 0 seguía recibiendo toques. */
    private void mostrarBarraInferior(float alpha) {
        if (b == null) return;
        boolean sinAcciones = b.barIdle.getVisibility() == View.GONE && b.barActive.getVisibility() == View.GONE;
        b.bottomBar.setAlpha(alpha);
        b.bottomBar.setVisibility(sinAcciones || alpha <= 0.01f ? View.INVISIBLE : View.VISIBLE);
    }

    /**
     * La parte baja de la lista queda fuera de la pantalla (panel a media altura) o tapada por la barra
     * de acciones: sin este hueco extra no se puede llegar a ver la última parada.
     */
    private void ajustarPaddingLista(int alturaVisible) {
        if (b == null) return;
        int alto = b.coordinator.getHeight();
        if (alto == 0) return;
        int reserva = margenExpandido();
        int fuera = Math.max(0, alto - alturaVisible - reserva) + b.bottomBar.getHeight();
        b.listaParadas.setPadding(0, 0, 0, fuera + MarcadorUtils.dp(requireContext(), 8));
    }

    // ---------------------------------------------------------------- Lista

    private void configurarLista() {
        adapter = new ParadaAdapter(this);
        b.listaParadas.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.listaParadas.setAdapter(adapter);
        b.listaParadas.setItemAnimator(null);
    }

    private void configurarBusqueda() {
        b.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int bf, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!ignorarCambioBusqueda) vm.setFiltroBusqueda(s.toString());
            }
        });
        String filtro = vm.getFiltroBusqueda().getValue();
        if (filtro != null && !filtro.isEmpty()) {
            ignorarCambioBusqueda = true;
            b.searchInput.setText(filtro);
            ignorarCambioBusqueda = false;
        }
        // Enter/Buscar en el teclado: si nada coincide, ofrece añadir el texto como parada nueva
        b.searchInput.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String texto = tv.getText().toString().trim();
                if (!texto.isEmpty() && adapter.getItemCount() == 0) abrirAnadirParada(texto);
                else ocultarTeclado();
                return true;
            }
            return false;
        });
        // Al enfocar la búsqueda conviene ver la lista entera: el panel se expande solo
        b.searchInput.setOnFocusChangeListener((v, tieneFoco) -> {
            if (tieneFoco) vm.setListaExpandida(true);
        });
        b.listaVacia.setOnClickListener(v -> abrirAnadirParada(b.searchInput.getText().toString().trim()));
        // Al añadir una parada desde el diálogo se limpia la búsqueda para que se vea en la lista
        getChildFragmentManager().setFragmentResultListener(AnadirParadaDialog.RESULTADO, getViewLifecycleOwner(),
                (clave, datos) -> {
                    if (b != null) b.searchInput.setText("");
                    ocultarTeclado();
                });
        getChildFragmentManager().setFragmentResultListener(ABRIR_EDICION, getViewLifecycleOwner(),
                (clave, datos) -> editarParada(datos.getLong(EditarParadaFragment.ARG_PARADA_ID)));
        // Escanear la etiqueta del paquete en vez de teclear la dirección
        b.btnScan.setOnClickListener(v -> {
            ocultarTeclado();
            irA(R.id.action_ruta_to_escaner, null);
        });
        // El escáner es un destino de navegación: su resultado llega por el FragmentManager padre
        getParentFragmentManager().setFragmentResultListener(EscanerFragment.RESULTADO, getViewLifecycleOwner(),
                (clave, datos) -> AnadirParadaDialog.deEtiqueta(
                        datos.getString(EscanerFragment.ARG_DIRECCION),
                        datos.getString(EscanerFragment.ARG_ZONA),
                        datos.getString(EscanerFragment.ARG_DESTINATARIO),
                        datos.getString(EscanerFragment.ARG_TELEFONO),
                        datos.getString(EscanerFragment.ARG_CODIGO)
                ).show(getChildFragmentManager(), "anadir"));
        b.btnMic.setOnClickListener(v -> {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES");
            try {
                reconocerVoz.launch(i);
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.speech_not_available, Toast.LENGTH_SHORT).show();
            }
        });
        b.btnMore.setOnClickListener(this::mostrarMenu);
    }

    private void abrirAnadirParada(String direccionInicial) {
        ocultarTeclado();
        AnadirParadaDialog.nueva(direccionInicial.isEmpty() ? null : direccionInicial)
                .show(getChildFragmentManager(), "anadir");
    }

    private void ocultarTeclado() {
        if (b == null) return;
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(b.searchInput.getWindowToken(), 0);
        b.searchInput.clearFocus();
    }

    private void mostrarMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenuInflater().inflate(R.menu.ruta_more, menu.getMenu());
        boolean pruebas = (requireContext().getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        menu.getMenu().findItem(R.id.menu_simulate).setVisible(pruebas);
        menu.getMenu().findItem(R.id.menu_clear_search).setVisible(b.searchInput.length() > 0);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.menu_routes) {
                irA(R.id.action_ruta_to_rutas, null);
            } else if (id == R.id.menu_optimize) {
                vm.optimizarSolo(this::avisarDelOrden);
            } else if (id == R.id.menu_scan) {
                irA(R.id.action_ruta_to_escaner, null);
            } else if (id == R.id.menu_add_stop) {
                abrirAnadirParada(b.searchInput.getText().toString().trim());
            } else if (id == R.id.menu_share) {
                compartirRuta();
            } else if (id == R.id.menu_auto_order) {
                vm.ordenarAutomaticamente();
                Toast.makeText(requireContext(), R.string.route_reordered, Toast.LENGTH_SHORT).show();
            } else if (id == R.id.menu_clear_search) {
                b.searchInput.setText("");
            } else if (id == R.id.menu_simulate) {
                elegirSimulacion();
            } else if (id == R.id.menu_reset_demo) {
                vm.restaurarDemo();
                Toast.makeText(requireContext(), R.string.route_reset, Toast.LENGTH_SHORT).show();
            }
            return true;
        });
        menu.show();
    }

    /** Simula ir por carretera a cualquier parada pendiente, sea o no la que toca. */
    private void elegirSimulacion() {
        if (!vm.isRutaIniciada() || ultimaUbicacion == null) {
            Toast.makeText(requireContext(), R.string.simulate_need_route, Toast.LENGTH_SHORT).show();
            return;
        }
        List<Parada> destinos = new ArrayList<>();
        List<String> nombres = new ArrayList<>();
        for (Parada p : vm.rutaActual().getParadas()) {
            if (p.isCompletada() || !p.tieneCoordenadas()) continue;
            destinos.add(p);
            nombres.add(p.getDireccion());
        }
        MaterialAlertDialogBuilder dialogo = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.simulate_to)
                .setItems(nombres.toArray(new String[0]), (d, i) -> simularHasta(destinos.get(i)))
                .setNegativeButton(R.string.cancel, null);
        if (Simulador.activo()) dialogo.setNeutralButton(R.string.simulate_stop, (d, w) -> Simulador.parar());
        dialogo.show();
    }

    private void simularHasta(Parada destino) {
        double[] desde = {ultimaUbicacion.getLatitude(), ultimaUbicacion.getLongitude()};
        double[] hasta = {destino.getLatitud(), destino.getLongitud()};
        String userAgent = ((SmartRouteApp) requireActivity().getApplication()).getUserAgent();
        EnrutadorOsrm.calcular(Arrays.asList(desde, hasta), true, "", userAgent, r -> {
            if (!vm.isRutaIniciada()) return;
            List<double[]> camino = new ArrayList<>();
            camino.add(desde);
            if (r != null) for (int i = 0; i < r.numPuntos(); i++) camino.add(new double[]{r.lats[i], r.lons[i]});
            camino.add(hasta);
            Simulador.recorrer(camino);
        });
    }

    // ---------------------------------------------------------------- Botones

    private void configurarBotones() {
        b.routeCity.setOnClickListener(v -> irA(R.id.action_ruta_to_rutas, null));
        b.btnVacioAnadir.setOnClickListener(v -> abrirAnadirParada(""));
        b.btnVacioEscanear.setOnClickListener(v -> irA(R.id.action_ruta_to_escaner, null));
        b.btnStart.setOnClickListener(v -> pedirPermisosEIniciar());
        b.btnStop.setOnClickListener(v -> confirmarParar());
        // "Siguiente parada": su hoja de entrega; mantener pulsado abre Google Maps / la app de mapas
        b.btnNext.setOnClickListener(v -> {
            Parada siguiente = vm.rutaActual().primeraPendiente();
            if (paradaTarjeta != null) abrirAcciones(paradaTarjeta.getId());
            else if (siguiente != null) NavegacionExterna.abrir(requireContext(), siguiente);
        });
    }

    private void pedirPermisosEIniciar() {
        if (UbicacionPuntual.hayPermiso(requireContext())) {
            comprobarUbicacionEIniciar();
            return;
        }
        pedirPermisosUbicacion(true);
    }

    private void comprobarUbicacionEIniciar() {
        if (ubicacionApagada()) ofrecerActivarUbicacion(R.string.start_without_gps, this::iniciarRuta);
        else iniciarRuta();
    }

    private boolean ubicacionApagada() {
        LocationManager lm = ContextCompat.getSystemService(requireContext(), LocationManager.class);
        return lm != null && !LocationManagerCompat.isLocationEnabled(lm);
    }

    /** Con la ubicación del móvil apagada el GPS no responde nunca: se dice y se lleva a los ajustes. */
    private void ofrecerActivarUbicacion(int textoSeguir, @Nullable Runnable seguirSinGps) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.location_off_title)
                .setMessage(R.string.location_off_message)
                .setNegativeButton(textoSeguir, (d, w) -> {
                    if (seguirSinGps != null) seguirSinGps.run();
                })
                .setPositiveButton(R.string.open_settings, (d, w) ->
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                .show();
    }

    private void ofrecerAjustesDeLaApp() {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.permission_blocked)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.open_settings, (d, w) ->
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", requireContext().getPackageName(), null))))
                .show();
    }

    /** Parar no se deshace: al volver a iniciar se reordenan las paradas. */
    private void confirmarParar() {
        int pendientes = vm.rutaActual().getPendientes();
        if (pendientes == 0) {
            vm.pararRuta();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.stop_route)
                .setMessage(getResources().getQuantityString(R.plurals.stop_route_confirm, pendientes, pendientes))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.stop_route, (d, w) -> vm.pararRuta())
                .show();
    }

    /** @param paraIniciarRuta true si al conceder el permiso debe arrancar la ruta; false = solo centrar */
    private void pedirPermisosUbicacion(boolean paraIniciarRuta) {
        permisoParaIniciarRuta = paraIniciarRuta;
        List<String> permisos = new ArrayList<>();
        permisos.add(Manifest.permission.ACCESS_FINE_LOCATION);
        permisos.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permisos.add(Manifest.permission.POST_NOTIFICATIONS);
        pedirPermisos.launch(permisos.toArray(new String[0]));
    }

    /** Arranca la ruta ordenando antes las paradas por carretera desde donde está el repartidor. */
    private void iniciarRuta() {
        vm.setListaExpandida(false);
        vm.optimizarYArrancar(this::avisarDelOrden);
    }

    /**
     * El GPS corre solo mientras la ruta está en curso. Se decide al pintar la ruta, y no en los botones,
     * para que también arranque si el sistema cerró la app y pare al abrir otra ruta sin iniciar.
     */
    private void sincronizarGps(boolean rutaIniciada) {
        Intent servicio = new Intent(requireContext(), GpsTrackingService.class);
        if (!rutaIniciada) requireContext().stopService(servicio);
        else if (UbicacionPuntual.hayPermiso(requireContext())) ContextCompat.startForegroundService(requireContext(), servicio);
    }

    /** Un mensaje distinto por desenlace: anunciar "ordenado por carretera" sin haberlo hecho
     * dejaria al repartidor confiando en un orden que nadie calculo. */
    private void avisarDelOrden(RutaRepository.ResultadoOrden resultado) {
        if (b == null || resultado == RutaRepository.ResultadoOrden.CANCELADO) return;
        int mensaje;
        switch (resultado) {
            case POR_CARRETERA:
                mensaje = R.string.route_optimized;
                break;
            case SIN_POSICION:
                mensaje = R.string.route_optimized_no_position;
                break;
            case RUTA_LARGA:
                mensaje = R.string.route_optimized_long;
                break;
            case SIN_PARADAS:
                mensaje = R.string.route_optimize_nothing;
                break;
            case EN_CURSO:
                mensaje = R.string.optimizing;
                break;
            default:
                mensaje = R.string.route_optimized_offline;
        }
        Toast.makeText(requireContext(), mensaje, Toast.LENGTH_LONG).show();
    }

    /** "1 parada" / "8 paradas" */
    private String numParadas(Ruta r) {
        return getResources().getQuantityString(R.plurals.stops_count, r.getTotal(), r.getTotal());
    }

    private void compartirRuta() {
        Ruta r = vm.rutaActual();
        StringBuilder sb = new StringBuilder(getString(R.string.share_route_header, r.getCiudad(), numParadas(r), Navegador.formatoDistancia(r.getDistanciaTotalKm() * 1000))).append('\n');
        List<Parada> ps = r.getParadas();
        for (int i = 0; i < ps.size(); i++) {
            Parada p = ps.get(i);
            sb.append(getString(R.string.share_route_line, i + 1, p.getDireccion(), p.getZona(), ParadaAdapter.hora(p))).append('\n');
        }
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_route_subject))
                .putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(i, getString(R.string.share_route)));
    }

    /** Un doble toque llega cuando ya se está en el otro destino: navegar otra vez cerraría la app. */
    private void irA(int accion, @Nullable Bundle args) {
        NavController nav = NavHostFragment.findNavController(this);
        if (nav.getCurrentDestination() != null && nav.getCurrentDestination().getId() == R.id.rutaFragment) {
            nav.navigate(accion, args);
        }
    }

    /** Popup Entregado / No entregado, sin apilar dos si se toca dos veces. */
    private void abrirAcciones(long paradaId) {
        if (getChildFragmentManager().findFragmentByTag("accion") == null) {
            AccionParadaBottomSheet.nueva(paradaId).showNow(getChildFragmentManager(), "accion");
        }
    }

    /** Tras marcar una parada, unos segundos para corregir un toque equivocado. */
    private void ofrecerDeshacer(@Nullable Long paradaId) {
        if (paradaId == null || b == null) return;
        vm.avisoMarcadaVisto();
        Parada p = vm.parada(paradaId);
        if (p == null || !p.isCompletada()) return;
        irAPendiente = true;
        renderLista(vm.rutaActual());
        Snackbar aviso = Snackbar.make(b.coordinator, getString(R.string.stop_marked, p.getDireccion()), 6000)
                .setAction(R.string.undo, v -> vm.reiniciarParada(paradaId));
        aviso.setAnchorView(b.bottomBar);
        aviso.getView().setElevation(MarcadorUtils.dp(requireContext(), 16)); // por encima del panel (12dp)
        aviso.show();
    }

    // ---------------------------------------------------------------- Adapter callbacks

    @Override
    public void onParadaClick(long paradaId) {
        if (vm.isRutaIniciada()) {
            abrirAcciones(paradaId);
        } else {
            editarParada(paradaId);
        }
    }

    private void editarParada(long paradaId) {
        Bundle args = new Bundle();
        args.putLong(EditarParadaFragment.ARG_PARADA_ID, paradaId);
        irA(R.id.action_ruta_to_editar, args);
    }

    @Override
    public void onReiniciar(long paradaId) {
        Parada p = vm.parada(paradaId);
        if (p == null) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cd_reset_stop)
                .setMessage(getString(R.string.reset_stop_confirm, p.getDireccion()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.cd_reset_stop, (d, w) -> vm.reiniciarParada(paradaId))
                .show();
    }

    // ---------------------------------------------------------------- Render

    private void render(Ruta ruta) {
        boolean iniciada = ruta.isIniciada();
        boolean terminada = ruta.getTotal() > 0 && ruta.getPendientes() == 0;
        if (!Objects.equals(ruta.getId(), rutaPintada)) { // otra ruta: ni su cámara ni su lista son las de antes
            rutaPintada = ruta.getId();
            seguir = false;
            camaraAjustada = false;
            irAPendiente = true;
        }
        String km = Navegador.formatoDistancia(ruta.getDistanciaTotalKm() * 1000);
        b.routeMeta.setText(terminada ? getString(R.string.route_meta_done, numParadas(ruta), km)
                : getString(R.string.route_meta, ruta.getHoraFinEstimada(), numParadas(ruta), km));
        b.routeCity.setText(ruta.getNombre() == null || ruta.getNombre().isEmpty()
                ? ruta.getCiudad() : ruta.getNombre());
        b.bannerActive.setVisibility(iniciada ? View.VISIBLE : View.GONE);
        b.barIdle.setVisibility(iniciada || ruta.getPendientes() == 0 ? View.GONE : View.VISIBLE);
        b.barActive.setVisibility(iniciada ? View.VISIBLE : View.GONE);
        b.btnStop.setText(terminada ? R.string.finish_route : R.string.stop_route);
        b.btnNext.setVisibility(ruta.getPendientes() == 0 ? View.GONE : View.VISIBLE);
        int min = ruta.getMinutosEstimados();
        b.txtDuration.setText(getString(R.string.duration_format, min / 60, min % 60));

        aplicarPantallaEncendida(iniciada);
        // Entrar / salir del modo navegación
        if (iniciada && !navegando) {
            navegando = true;
            seguir = true;
            desviosSeguidos = 0;
            irAPendiente = true;
            sincronizarGps(true);
            if (ultimaUbicacion != null) centrarEnMi(true);
        } else if (!iniciada && navegando) {
            navegando = false;
            seguir = false;
            b.map.setMapOrientation(0f);
            camaraAjustada = false;
        }
        configurarAlturas();
        if (!iniciada) sincronizarGps(false);
        actualizarFab();
        renderLista(ruta);
        renderMapa(ruta);
        actualizarNavegacion();
    }

    /** Con la ruta en curso la pantalla no se apaga (ajuste del perfil). */
    private void aplicarPantallaEncendida(boolean rutaIniciada) {
        boolean activar = rutaIniciada
                && ((SmartRouteApp) requireActivity().getApplication()).getPreferencias().isPantallaEncendida();
        if (activar) {
            requireActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            requireActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /** Al abrir, iniciar o marcar: lo que importa es la siguiente parada, no las ya hechas de arriba. */
    private void mostrarPrimeraPendiente() {
        Parada p = vm.rutaActual().primeraPendiente();
        if (b == null || !irAPendiente || p == null) return;
        irAPendiente = false;
        for (int i = 0; i < adapter.getItemCount(); i++) {
            if (adapter.getCurrentList().get(i).id != p.getId()) continue;
            ((LinearLayoutManager) b.listaParadas.getLayoutManager()).scrollToPositionWithOffset(i, 0);
            return;
        }
    }

    private void renderLista(Ruta ruta) {
        if (ruta == null || b == null) return;
        List<ParadaAdapter.Item> items = ParadaAdapter.construir(ruta, vm.getFiltroBusqueda().getValue());
        adapter.submitList(items, this::mostrarPrimeraPendiente);
        String filtro = vm.getFiltroBusqueda().getValue();
        boolean rutaVacia = ruta.getTotal() == 0;
        b.estadoVacio.setVisibility(rutaVacia ? View.VISIBLE : View.GONE);
        b.listaVacia.setText(getString(R.string.no_results_add, filtro == null ? "" : filtro.trim()));
        b.listaVacia.setVisibility(items.isEmpty() && !rutaVacia ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        requireActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (b != null) b.map.onDetach();
        marcadores.clear();
        polilinea = null;
        miPosicion = null;
        camaraAjustada = false;
        navegando = false;
        b = null;
        super.onDestroyView();
    }
}
