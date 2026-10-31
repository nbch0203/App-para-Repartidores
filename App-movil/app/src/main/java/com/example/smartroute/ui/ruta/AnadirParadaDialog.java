package com.example.smartroute.ui.ruta;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.smartroute.R;
import com.example.smartroute.databinding.DialogAnadirParadaBinding;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.GeocoderUtils;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Diálogo "Añadir parada": busca la dirección, deja elegir entre las coincidencias y avisa si la
 * parada cae lejos de la zona de reparto (evita colar una calle del mismo nombre en otra ciudad).
 */
public class AnadirParadaDialog extends DialogFragment {

    /** Clave del FragmentResult que se emite al añadir la parada (el RutaFragment limpia la búsqueda). */
    public static final String RESULTADO = "parada_anadida";
    private static final String ARG_DIRECCION = "direccion";
    private static final String ARG_ZONA = "zona";
    private static final String ARG_DESTINATARIO = "destinatario";
    private static final String ARG_TELEFONO = "telefono";
    private static final String ARG_CODIGO = "codigo";

    public static AnadirParadaDialog nueva() {
        return nueva(null);
    }

    /** @param direccionInicial texto ya escrito en el buscador, o null */
    public static AnadirParadaDialog nueva(@Nullable String direccionInicial) {
        AnadirParadaDialog d = new AnadirParadaDialog();
        Bundle args = new Bundle();
        if (direccionInicial != null) args.putString(ARG_DIRECCION, direccionInicial);
        d.setArguments(args);
        return d;
    }

    /** Alta a partir de una etiqueta escaneada: llega todo prerrellenado. */
    public static AnadirParadaDialog deEtiqueta(@Nullable String direccion, @Nullable String zona,
                                                @Nullable String destinatario,
                                                @Nullable String telefono, @Nullable String codigo) {
        AnadirParadaDialog d = new AnadirParadaDialog();
        Bundle args = new Bundle();
        args.putString(ARG_DIRECCION, direccion);
        args.putString(ARG_ZONA, zona);
        args.putString(ARG_DESTINATARIO, destinatario);
        args.putString(ARG_TELEFONO, telefono);
        args.putString(ARG_CODIGO, codigo);
        d.setArguments(args);
        return d;
    }

    private DialogAnadirParadaBinding b;
    private RutaViewModel vm;
    @Nullable
    private String zonaEtiqueta;
    @Nullable
    private String telefono;
    @Nullable
    private String codigo;

    @NonNull
    @Override
    public Dialog onCreateDialog(@NonNull Bundle savedInstanceState) {
        b = DialogAnadirParadaBinding.inflate(getLayoutInflater());
        vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);
        Bundle args = getArguments() == null ? Bundle.EMPTY : getArguments();
        String inicial = args.getString(ARG_DIRECCION);
        if (inicial != null && !inicial.isEmpty()) {
            b.entradaDireccion.setText(inicial);
            b.entradaDestinatario.requestFocus();
        }
        String destinatario = args.getString(ARG_DESTINATARIO);
        if (destinatario != null && !destinatario.isEmpty()) b.entradaDestinatario.setText(destinatario);
        zonaEtiqueta = args.getString(ARG_ZONA);
        telefono = args.getString(ARG_TELEFONO);
        codigo = args.getString(ARG_CODIGO);
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.add_stop_title)
                .setView(b.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.add, null) // se sobreescribe para no cerrar hasta geocodificar
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setOnClickListener(v -> buscar(ok));
        });
        return dialog;
    }

    private void buscar(Button ok) {
        String direccion = texto(b.entradaDireccion.getText());
        if (direccion.isEmpty()) {
            Toast.makeText(requireContext(), R.string.address_required, Toast.LENGTH_SHORT).show();
            return;
        }
        ok.setEnabled(false);
        b.txtEstado.setText(R.string.searching_address);
        b.txtEstado.setVisibility(View.VISIBLE);
        vm.buscarDireccion(direccion, zonaEtiqueta,
                resultados -> {
                    if (b == null || !isAdded()) return;
                    ok.setEnabled(true);
                    b.txtEstado.setVisibility(View.GONE);
                    if (resultados.isEmpty()) {
                        // Sin coordenadas la parada se lista pero no aparece en el mapa
                        anadir(direccion, zonaEtiqueta == null ? "" : zonaEtiqueta, null, null);
                        Toast.makeText(requireContext(), R.string.address_no_coords, Toast.LENGTH_LONG).show();
                    } else if (resultados.size() == 1) {
                        confirmarYAnadir(resultados.get(0), direccion, true);
                    } else {
                        elegir(resultados, direccion);
                    }
                });
    }

    /** Varias coincidencias: que el repartidor elija cuál es (evita la calle homónima de otra ciudad). */
    private void elegir(List<GeocoderUtils.Resultado> resultados, String escrita) {
        double[] centro = vm.centroZona();
        String[] opciones = new String[resultados.size()];
        for (int i = 0; i < resultados.size(); i++) {
            GeocoderUtils.Resultado r = resultados.get(i);
            String linea = r.lineaCompleta();
            double km = distanciaAlCentro(r, centro);
            opciones[i] = km > 1 ? getString(R.string.address_option_far, linea, Formatos.km(km)) : linea;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.choose_address_hint)
                .setItems(opciones, (d, which) -> confirmarYAnadir(resultados.get(which), escrita, false))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /**
     * Pide confirmación si cae muy lejos o si es la única coincidencia y está en otro municipio
     * (elegida en la lista, el repartidor ya la ha visto).
     */
    private void confirmarYAnadir(GeocoderUtils.Resultado r, String escrita, boolean unica) {
        double km = distanciaAlCentro(r, vm.centroZona());
        if (unica && vm.esDudosa(r, escrita, zonaEtiqueta)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.check_address)
                    .setMessage(getString(R.string.check_address_message,
                            km > 1 ? getString(R.string.address_option_far, r.lineaCompleta(), Formatos.km(km)) : r.lineaCompleta()))
                    .setNegativeButton(R.string.fix_address, null)
                    .setPositiveButton(R.string.address_is_right, (d, w) -> usar(r, escrita))
                    .show();
        } else if (km > GeocoderUtils.LEJOS_KM) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.choose_address)
                    .setMessage(getString(R.string.address_far_warning, Formatos.km(km)))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.add_anyway, (d, w) -> usar(r, escrita))
                    .show();
        } else {
            usar(r, escrita);
        }
    }

    private void usar(GeocoderUtils.Resultado r, String escrita) {
        // Se guarda lo escrito: el geocodificador descarta el piso y la puerta (y a veces el número)
        String zona = r.zona().isEmpty() && zonaEtiqueta != null ? zonaEtiqueta : r.zona();
        anadir(escrita, zona, r.lat(), r.lon());
    }

    private double distanciaAlCentro(GeocoderUtils.Resultado r, @Nullable double[] centro) {
        if (centro == null || !r.tieneCoordenadas()) return 0;
        return DistanciaUtils.kmEntre(centro[0], centro[1], r.lat(), r.lon());
    }

    private void anadir(String direccion, String zona, @Nullable Double lat, @Nullable Double lon) {
        vm.anadirParada(texto(b.entradaDestinatario.getText()), direccion, zona, lat, lon, telefono, codigo);
        Toast.makeText(requireContext(), R.string.stop_added, Toast.LENGTH_SHORT).show();
        getParentFragmentManager().setFragmentResult(RESULTADO, Bundle.EMPTY);
        dismiss();
    }

    private static String texto(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
