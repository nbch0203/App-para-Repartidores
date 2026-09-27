package com.example.smartroute.ui.ruta;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.example.smartroute.R;
import com.example.smartroute.databinding.FragmentEscanerBinding;
import com.example.smartroute.models.DatosEtiqueta;
import com.example.smartroute.util.EtiquetaParser;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Escaneo de etiquetas de paquetería con la cámara: lee a la vez los códigos de barras/QR y el
 * texto impreso (OCR) y compone los datos de la parada. Los modelos van embebidos en la app:
 * funciona sin conexión y sin ninguna API key.
 */
public class EscanerFragment extends Fragment {

    /** Resultado que recoge {@link RutaFragment} para abrir "Añadir parada" ya relleno. */
    public static final String RESULTADO = "etiqueta_escaneada";
    public static final String ARG_DIRECCION = "direccion";
    public static final String ARG_ZONA = "zona";
    public static final String ARG_DESTINATARIO = "destinatario";
    public static final String ARG_TELEFONO = "telefono";
    public static final String ARG_CODIGO = "codigo";

    /** No conviene analizar todos los fotogramas: uno cada poco basta y ahorra batería. */
    private static final long INTERVALO_ANALISIS_MS = 350;

    private FragmentEscanerBinding b;
    private ExecutorService ejecutor;
    private BarcodeScanner lectorCodigos;
    private TextRecognizer lectorTexto;
    @Nullable
    private Camera camara;
    private boolean linterna;
    private long ultimoAnalisis;
    private final AtomicBoolean analizando = new AtomicBoolean(false);
    /** Evita usar los lectores de ML Kit después de cerrarlos al destruir la vista. */
    private volatile boolean cerrado;
    /** Datos acumulados: el código puede leerse en un fotograma y la dirección en otro. */
    private DatosEtiqueta acumulado = new DatosEtiqueta();

    private ActivityResultLauncher<String> pedirCamara;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pedirCamara = registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedido -> {
            if (concedido) {
                arrancarCamara();
            } else {
                Toast.makeText(requireContext(), R.string.scan_permission_needed, Toast.LENGTH_LONG).show();
                volver();
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = FragmentEscanerBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ejecutor = Executors.newSingleThreadExecutor();
        // Formatos habituales en etiquetas de paquetería
        lectorCodigos = BarcodeScanning.getClient(new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39,
                        Barcode.FORMAT_CODE_93, Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_PDF417,
                        Barcode.FORMAT_EAN_13, Barcode.FORMAT_ITF, Barcode.FORMAT_AZTEC)
                .build());
        lectorTexto = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        b.btnCerrar.setOnClickListener(v -> volver());
        b.btnReintentar.setOnClickListener(v -> {
            acumulado = new DatosEtiqueta();
            render();
        });
        b.btnUsar.setOnClickListener(v -> devolverResultado());
        b.btnLinterna.setOnClickListener(v -> alternarLinterna());

        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            arrancarCamara();
        } else {
            pedirCamara.launch(Manifest.permission.CAMERA);
        }
        render();
    }

    // ---------------------------------------------------------------- cámara

    private void arrancarCamara() {
        ListenableFuture<ProcessCameraProvider> futuro = ProcessCameraProvider.getInstance(requireContext());
        futuro.addListener(() -> {
            if (b == null) return;
            try {
                ProcessCameraProvider proveedor = futuro.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(b.preview.getSurfaceProvider());

                ImageAnalysis analisis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analisis.setAnalyzer(ejecutor, this::analizar);

                proveedor.unbindAll();
                camara = proveedor.bindToLifecycle(getViewLifecycleOwner(), CameraSelector.DEFAULT_BACK_CAMERA, preview, analisis);
                b.btnLinterna.setVisibility(camara.getCameraInfo().hasFlashUnit() ? View.VISIBLE : View.GONE);
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.scan_camera_error, Toast.LENGTH_LONG).show();
                volver();
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void alternarLinterna() {
        if (camara == null || !camara.getCameraInfo().hasFlashUnit()) return;
        linterna = !linterna;
        camara.getCameraControl().enableTorch(linterna);
        b.btnLinterna.setIconTint(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), linterna ? R.color.stop_orange : android.R.color.white)));
    }

    /** Analiza un fotograma con los dos lectores y combina lo que encuentre. */
    @SuppressLint("UnsafeOptInUsageError") // getImage() es estable en CameraX 1.4
    private void analizar(@NonNull ImageProxy imagen) {
        long ahora = System.currentTimeMillis();
        if (b == null || cerrado || ahora - ultimoAnalisis < INTERVALO_ANALISIS_MS
                || analizando.get() || imagen.getImage() == null) {
            imagen.close();
            return;
        }
        ultimoAnalisis = ahora;
        analizando.set(true);
        InputImage entrada = InputImage.fromMediaImage(imagen.getImage(), imagen.getImageInfo().getRotationDegrees());

        // Los dos lectores trabajan sobre el mismo fotograma y se combinan cuando ambos terminan
        Task<List<Barcode>> tareaCodigos = lectorCodigos.process(entrada);
        Task<Text> tareaTexto = lectorTexto.process(entrada);
        Tasks.whenAllComplete(tareaCodigos, tareaTexto).addOnCompleteListener(t -> {
            List<String> codigos = new ArrayList<>();
            if (tareaCodigos.isSuccessful() && tareaCodigos.getResult() != null) {
                for (Barcode bc : tareaCodigos.getResult()) {
                    String valor = bc.getRawValue();
                    if (valor != null && !valor.trim().isEmpty()) codigos.add(valor);
                }
            }
            String texto = tareaTexto.isSuccessful() && tareaTexto.getResult() != null
                    ? tareaTexto.getResult().getText() : null;
            aplicar(texto, codigos);
            analizando.set(false);
            imagen.close();
        });
    }

    /** Se ejecuta en el hilo principal (los listeners de ML Kit lo usan por defecto). */
    private void aplicar(@Nullable String texto, List<String> codigos) {
        if (b == null) return;
        DatosEtiqueta nuevos = EtiquetaParser.parsear(texto, codigos);
        if (!nuevos.esUtil()) return;
        acumulado.completarCon(nuevos);
        render();
    }

    // ---------------------------------------------------------------- UI

    private void render() {
        if (b == null) return;
        boolean hayDireccion = acumulado.tieneDireccion();
        boolean util = acumulado.esUtil();

        mostrar(b.txtDireccion, acumulado.direccion);
        mostrar(b.txtZona, acumulado.zona);
        String contacto = DatosEtiqueta.noVacio(acumulado.destinatario) ? acumulado.destinatario : "";
        if (DatosEtiqueta.noVacio(acumulado.telefono)) {
            contacto = contacto.isEmpty() ? acumulado.telefono : contacto + " · " + acumulado.telefono;
        }
        mostrar(b.txtDestinatario, contacto);
        mostrar(b.txtCodigo, DatosEtiqueta.noVacio(acumulado.codigo)
                ? getString(R.string.scan_code, acumulado.codigo) : null);

        b.estado.setText(hayDireccion ? R.string.scan_found
                : util ? R.string.scan_only_code : R.string.scan_searching);
        b.btnUsar.setEnabled(util);
        b.btnUsar.setText(hayDireccion ? R.string.scan_use : R.string.scan_use_partial);
    }

    private void mostrar(android.widget.TextView tv, @Nullable String texto) {
        boolean hay = !TextUtils.isEmpty(texto);
        tv.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (hay) tv.setText(texto);
    }

    private void devolverResultado() {
        Bundle datos = new Bundle();
        datos.putString(ARG_DIRECCION, acumulado.direccion);
        datos.putString(ARG_ZONA, acumulado.zona);
        datos.putString(ARG_DESTINATARIO, acumulado.destinatario);
        datos.putString(ARG_TELEFONO, acumulado.telefono);
        datos.putString(ARG_CODIGO, acumulado.codigo);
        getParentFragmentManager().setFragmentResult(RESULTADO, datos);
        volver();
    }

    private void volver() {
        NavHostFragment.findNavController(this).navigateUp();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        cerrado = true;
        if (ejecutor != null) ejecutor.shutdown();
        if (lectorCodigos != null) lectorCodigos.close();
        if (lectorTexto != null) lectorTexto.close();
        camara = null;
        b = null;
    }
}
