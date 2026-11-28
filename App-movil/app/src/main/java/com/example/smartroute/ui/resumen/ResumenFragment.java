package com.example.smartroute.ui.resumen;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.example.smartroute.R;
import com.example.smartroute.SmartRouteApp;
import com.example.smartroute.data.Historial;
import com.example.smartroute.data.Preferencias;
import com.example.smartroute.databinding.FragmentResumenBinding;
import com.example.smartroute.databinding.ItemIncidenciaResumenBinding;
import com.example.smartroute.databinding.TileResumenBinding;
import com.example.smartroute.models.EstadoParada;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Reporte;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.viewmodel.RutaViewModel;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Pantalla "Resumen del reparto" (ResumenScreen del prototipo): estadísticas, gráfica y exportación. */
public class ResumenFragment extends Fragment {

    private FragmentResumenBinding b;
    private RutaViewModel vm;
    private ActivityResultLauncher<String> crearDocumento;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // "Descargar informe": el usuario elige dónde guardar el .txt (Storage Access Framework)
        crearDocumento = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), uri -> {
            if (uri == null) return;
            try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IllegalStateException("sin stream");
                os.write(construirInforme().getBytes(StandardCharsets.UTF_8));
                Toast.makeText(requireContext(), R.string.report_saved, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.report_save_error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = FragmentResumenBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);

        b.fecha.setText(Formatos.fechaConDia(new Date()));
        b.cardTasa.setClipToOutline(true); // recorta el círculo decorativo a las esquinas redondeadas
        b.btnBack.setOnClickListener(v -> NavHostFragment.findNavController(this).navigateUp());

        configurarTile(b.tileEntregados, R.string.tile_delivered, R.color.success_bg, R.color.success_dark, R.color.success);
        configurarTile(b.tileIncidencias, R.string.tile_incidents, R.color.error_bg, R.color.error_dark, R.color.error);
        configurarTile(b.tilePendientes, R.string.tile_pending, R.color.card_alt, R.color.muted, R.color.subtle);

        vm.getRuta().observe(getViewLifecycleOwner(), this::render);

        b.btnDescargar.setOnClickListener(v ->
                crearDocumento.launch(getString(R.string.report_file_name, String.valueOf(System.currentTimeMillis()))));
        b.btnCorreo.setOnClickListener(v -> enviarCorreo());
    }

    private void configurarTile(TileResumenBinding t, int etiqueta, int fondo, int textoColor, int puntoColor) {
        t.etiqueta.setText(etiqueta);
        t.getRoot().setBackgroundTintList(ColorStateList.valueOf(color(fondo)));
        t.valor.setTextColor(color(textoColor));
        t.etiqueta.setTextColor(color(textoColor));
        t.punto.setBackgroundTintList(ColorStateList.valueOf(color(puntoColor)));
    }

    private void render(Ruta r) {
        if (r == null) return;
        int tasa = Reporte.tasaExito(r);
        SpannableString s = new SpannableString(tasa < 0 ? "—" : tasa + "%");
        if (tasa >= 0) s.setSpan(new RelativeSizeSpan(0.5f), s.length() - 1, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.tasa.setText(s);
        b.entregadosDe.setText(getResources().getQuantityString(R.plurals.delivered_of_total, r.getTotal(), r.getEntregadas(), r.getTotal()));
        b.cardCompletada.setVisibility(r.getTotal() > 0 && r.getPendientes() == 0 ? View.VISIBLE : View.GONE);

        b.tileEntregados.valor.setText(String.valueOf(r.getEntregadas()));
        b.tileIncidencias.valor.setText(String.valueOf(r.getIncidencias()));
        b.tilePendientes.valor.setText(String.valueOf(r.getPendientes()));

        // Gráfica con las entregas reales de los últimos 7 días (hoy incluido)
        Historial h = vm.getHistorial();
        b.grafica.setDatos(h.entregasUltimosDias(7), Historial.etiquetasUltimosDias(7));

        renderGanancias();

        b.listaIncidencias.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (Parada p : r.paradasCon(EstadoParada.INCIDENCIA)) {
            ItemIncidenciaResumenBinding fila = ItemIncidenciaResumenBinding.inflate(inflater, b.listaIncidencias, false);
            fila.destinatario.setText(p.getDestinatario());
            fila.direccion.setText(p.getDireccion());
            if (p.getIncidencia() != null) fila.motivo.setText(p.getIncidencia().getEtiqueta());
            b.listaIncidencias.addView(fila.getRoot());
        }
        b.seccionIncidencias.setVisibility(b.listaIncidencias.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    /** Ganancias del día (todas las rutas de hoy): entregas × tarifa configurada en el perfil. */
    private void renderGanancias() {
        Preferencias prefs = ((SmartRouteApp) requireActivity().getApplication()).getPreferencias();
        int tarifa = prefs.getTarifaCentimos(vm.usuarioId());
        if (tarifa <= 0) {
            b.cardGanancias.setVisibility(View.GONE);
            return;
        }
        b.cardGanancias.setVisibility(View.VISIBLE);
        int entregas = vm.getHistorial().entregasHoy();
        double total = entregas * tarifa / 100.0;
        b.txtGanancias.setText(getString(R.string.euros, String.format(Formatos.ES, "%.2f", total)));
        b.txtGananciasSub.setText(getResources().getQuantityString(R.plurals.earnings_sub, entregas, entregas,
                String.format(Formatos.ES, "%.2f", tarifa / 100.0)));
    }

    private String construirInforme() {
        Reporte rep = Reporte.desdeRuta(vm.rutaActual(), tipo -> getString(tipo.getEtiqueta()), Formatos.fechaLarga(new Date()));
        return rep.aTexto();
    }

    private void enviarCorreo() {
        String asunto = getString(R.string.report_mail_subject, Formatos.fechaLarga(new Date()));
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_SUBJECT, asunto)
                .putExtra(Intent.EXTRA_TEXT, construirInforme());
        try {
            startActivity(i);
            b.btnCorreo.setText(R.string.mail_opened);
            b.btnCorreo.setIconTint(ColorStateList.valueOf(color(R.color.success)));
            b.btnCorreo.setTextColor(color(R.color.success_dark));
            b.btnCorreo.postDelayed(() -> {
                if (b == null) return;
                b.btnCorreo.setText(R.string.send_by_mail);
                b.btnCorreo.setIconTint(ColorStateList.valueOf(color(R.color.primary)));
                b.btnCorreo.setTextColor(color(R.color.text));
            }, 3000);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.no_mail_app, Toast.LENGTH_SHORT).show();
        }
    }

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
