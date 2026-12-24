package com.example.smartroute.ui.ruta;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.smartroute.R;
import com.example.smartroute.databinding.BottomSheetAccionParadaBinding;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.TipoIncidencia;
import com.example.smartroute.util.Contacto;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.NavegacionExterna;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipDrawable;

import java.util.Date;

/** Popup al tocar una parada con la ruta en curso: "No entregado" / "Entregado" (StopActionPopup). */
public class AccionParadaBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_ID = "paradaId";

    public static AccionParadaBottomSheet nueva(long paradaId) {
        AccionParadaBottomSheet f = new AccionParadaBottomSheet();
        Bundle args = new Bundle();
        args.putLong(ARG_ID, paradaId);
        f.setArguments(args);
        return f;
    }

    private BottomSheetAccionParadaBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = BottomSheetAccionParadaBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        RutaViewModel vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);
        long id = requireArguments().getLong(ARG_ID);
        Parada p = vm.parada(id);
        if (p == null) {
            dismiss();
            return;
        }
        b.direccion.setText(p.getDireccion());
        mostrar(b.txtDestinatario, p.getDestinatario());
        String codigoPuerta = p.getCodigoPuerta();
        mostrar(b.txtCodigo, TextUtils.isEmpty(codigoPuerta) ? "" : getString(R.string.door_code, codigoPuerta));
        mostrar(b.txtNota, p.getNota());
        b.fecha.setText(p.isCompletada() ? Formatos.fechaCorta(new Date(p.getFechaEstadoMillis()))
                : getString(R.string.arrival_estimate, p.getHoraEstimada()));
        b.txtPaquete.setText(p.getCodigo());
        b.txtPaquete.setOnLongClickListener(v -> {
            Contacto.copiarTexto(requireContext(), p.getCodigo(), p.getCodigo());
            return true;
        });
        b.btnClose.setOnClickListener(v -> dismiss());
        b.btnGoogleMaps.setText(NavegacionExterna.nombreApp(requireContext()));
        b.btnGoogleMaps.setOnClickListener(v -> NavegacionExterna.abrir(requireContext(), p));
        // Llamar al destinatario: solo si la parada tiene teléfono
        b.btnLlamar.setEnabled(Contacto.tieneTelefono(p));
        b.btnLlamar.setAlpha(Contacto.tieneTelefono(p) ? 1f : 0.4f);
        b.btnLlamar.setOnClickListener(v -> Contacto.llamar(requireContext(), p));
        b.btnWhatsapp.setVisibility(Contacto.tieneTelefono(p) ? View.VISIBLE : View.GONE);
        b.btnWhatsapp.setOnClickListener(v -> Contacto.whatsapp(requireContext(), p));
        // Mantener pulsada la dirección la copia al portapapeles
        b.direccion.setOnLongClickListener(v -> {
            Contacto.copiarDireccion(requireContext(), p);
            return true;
        });
        b.btnEntregado.setOnClickListener(v -> {
            vm.marcarEntregado(id);
            dismiss();
        });
        b.btnNoEntregado.setOnClickListener(v -> {
            dismiss();
            IncidenciaBottomSheet.nueva(id).show(getParentFragmentManager(), "incidencia");
        });
        Parada siguiente = vm.rutaActual().primeraPendiente();
        b.btnIrAhora.setVisibility(p.isCompletada() || p == siguiente ? View.GONE : View.VISIBLE);
        b.btnIrAhora.setOnClickListener(v -> {
            vm.irAhora(id);
            Toast.makeText(requireContext(), getString(R.string.going_now, p.getDireccion()), Toast.LENGTH_SHORT).show();
            dismiss();
        });
        b.btnEditar.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putLong(EditarParadaFragment.ARG_PARADA_ID, id);
            getParentFragmentManager().setFragmentResult(RutaFragment.ABRIR_EDICION, args);
            dismiss();
        });
        crearChipsIncidencia(vm, id);
    }

    private static void mostrar(TextView vista, @Nullable String texto) {
        vista.setText(texto);
        vista.setVisibility(TextUtils.isEmpty(texto) ? View.GONE : View.VISIBLE);
    }

    /** Un chip por tipo de incidencia: un toque la registra y cierra el popup. */
    private void crearChipsIncidencia(RutaViewModel vm, long id) {
        for (TipoIncidencia tipo : TipoIncidencia.values()) {
            Chip chip = new Chip(requireContext());
            chip.setChipDrawable(ChipDrawable.createFromAttributes(requireContext(), null, 0,
                    R.style.Widget_SmartRoute_Chip_Incidencia));
            chip.setText(tipo.getEtiquetaCorta());
            chip.setCheckable(false);
            chip.setOnClickListener(v -> {
                vm.marcarIncidencia(id, tipo);
                Toast.makeText(requireContext(),
                        getString(R.string.incident_marked, getString(tipo.getEtiquetaCorta())),
                        Toast.LENGTH_SHORT).show();
                dismiss();
            });
            b.grupoIncidencias.addView(chip);
        }
    }

    /** Abierto del todo: en horizontal, a media altura solo asomaría el asa. */
    @Override
    public void onStart() {
        super.onStart();
        BottomSheetBehavior<?> panel = ((BottomSheetDialog) requireDialog()).getBehavior();
        panel.setSkipCollapsed(true);
        panel.setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
