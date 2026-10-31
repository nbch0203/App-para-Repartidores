package com.example.smartroute.ui.ruta;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.smartroute.databinding.BottomSheetIncidenciaBinding;
import com.example.smartroute.databinding.ItemTipoIncidenciaBinding;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.TipoIncidencia;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/** Selector del motivo de "No entregado" (IncidentModal del prototipo). */
public class IncidenciaBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_ID = "paradaId";

    public static IncidenciaBottomSheet nueva(long paradaId) {
        IncidenciaBottomSheet f = new IncidenciaBottomSheet();
        Bundle args = new Bundle();
        args.putLong(ARG_ID, paradaId);
        f.setArguments(args);
        return f;
    }

    private BottomSheetIncidenciaBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = BottomSheetIncidenciaBinding.inflate(inflater, container, false);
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
        b.btnClose.setOnClickListener(v -> dismiss());

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (TipoIncidencia tipo : TipoIncidencia.values()) {
            ItemTipoIncidenciaBinding fila = ItemTipoIncidenciaBinding.inflate(inflater, b.contenedorTipos, false);
            fila.etiqueta.setText(tipo.getEtiqueta());
            fila.getRoot().setOnClickListener(v -> {
                vm.marcarIncidencia(id, tipo);
                dismiss();
            });
            b.contenedorTipos.addView(fila.getRoot());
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
