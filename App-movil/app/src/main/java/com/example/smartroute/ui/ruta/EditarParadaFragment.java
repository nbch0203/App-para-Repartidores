package com.example.smartroute.ui.ruta;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.example.smartroute.R;
import com.example.smartroute.databinding.DialogTextoBinding;
import com.example.smartroute.databinding.FragmentEditarParadaBinding;
import com.example.smartroute.models.Parada;
import com.example.smartroute.util.Contacto;
import com.example.smartroute.util.GeocoderUtils;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.EtiquetaParser;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.MarcadorUtils;
import com.example.smartroute.util.NavegacionExterna;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/** Pantalla "Edita la parada" (EditStopScreen del prototipo). Los cambios se guardan al instante. */
public class EditarParadaFragment extends Fragment {

    public static final String ARG_PARADA_ID = "paradaId";
    private static final int[] TIEMPOS_MIN = {2, 5, 10, 15, 20, 30};

    private FragmentEditarParadaBinding b;
    private RutaViewModel vm;
    private Parada parada;   // copia de trabajo
    private long paradaId;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = FragmentEditarParadaBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);
        paradaId = requireArguments().getLong(ARG_PARADA_ID);
        Parada original = vm.parada(paradaId);
        if (original == null) {
            volver();
            return;
        }
        parada = original.clonar();
        int indice = vm.rutaActual().indiceDe(paradaId);

        // Cabecera
        int color = MarcadorUtils.colorParada(requireContext(), indice);
        b.pinCabecera.setImageBitmap(MarcadorUtils.bitmapPin(requireContext(), indice, parada.getEstado(), true));
        b.puntoColor.setBackgroundTintList(ColorStateList.valueOf(color));
        b.nombreColor.setText(MarcadorUtils.nombreColor(requireContext(), indice));
        b.txtPaquete.setText(parada.getCodigo());
        // Mantener pulsado el nº de paquete lo copia (útil para pegarlo en la app de la empresa)
        b.txtPaquete.setOnLongClickListener(v -> {
            Contacto.copiarTexto(requireContext(), parada.getCodigo(), parada.getCodigo());
            return true;
        });
        b.btnHelp.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.help_edit_stop).setPositiveButton(android.R.string.ok, null).show());
        b.btnCompletada.setOnClickListener(v -> {
            guardar();
            vm.marcarEntregado(paradaId);
            volver();
        });
        b.btnVolver.setOnClickListener(v -> volver());
        // Borrar una ya hecha la quitaría de las entregas (y ganancias) de hoy; si fue un error, antes se reinicia
        b.btnEliminar.setVisibility(parada.isCompletada() ? View.GONE : View.VISIBLE);
        b.btnEliminar.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_stop)
                .setMessage(getString(R.string.delete_stop_confirm, parada.getDireccion()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    vm.eliminarParada(paradaId);
                    Toast.makeText(requireContext(), R.string.stop_deleted, Toast.LENGTH_SHORT).show();
                    volver();
                })
                .show());
        b.btnGoogleMaps.setText(NavegacionExterna.nombreApp(requireContext()));
        b.btnGoogleMaps.setOnClickListener(v -> NavegacionExterna.abrir(requireContext(), parada));

        b.filaDestinatario.setOnClickListener(v -> pedirTexto(R.string.recipient_hint, parada.getDestinatario(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS, texto -> {
                    parada.setDestinatario(texto);
                    guardar();
                    renderTextos();
                }));

        // Teléfono: tocar la fila lo edita; los botones llaman o abren WhatsApp
        b.filaTelefono.setOnClickListener(v -> pedirTexto(R.string.phone_dialog_title, parada.getTelefono(),
                InputType.TYPE_CLASS_PHONE, texto -> {
                    parada.setTelefono(texto);
                    guardar();
                    renderTextos();
                }));
        b.btnLlamar.setOnClickListener(v -> Contacto.llamar(requireContext(), parada));
        b.btnWhatsapp.setOnClickListener(v -> Contacto.whatsapp(requireContext(), parada));
        // Mantener pulsada la dirección la copia al portapapeles
        b.direccion.setOnLongClickListener(v -> {
            Contacto.copiarDireccion(requireContext(), parada);
            return true;
        });

        // Código de puerta y nota (editables con un diálogo)
        b.filaCodigo.setOnClickListener(v -> pedirTexto(R.string.door_code_dialog_title, parada.getCodigoPuerta(),
                InputType.TYPE_CLASS_TEXT, texto -> {
                    parada.setCodigoPuerta(texto);
                    guardar();
                    renderTextos();
                }));
        b.txtNota.setOnClickListener(v -> pedirTexto(R.string.note_dialog_title, parada.getNota(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, texto -> {
                    parada.setNota(texto);
                    guardar();
                    renderTextos();
                }));

        // Localizador
        b.campoLocalizador.icono.setImageResource(R.drawable.ic_map_pin_edit);
        b.campoLocalizador.etiqueta.setText(R.string.localizador);
        b.campoLocalizador.valor.setTextColor(color(R.color.primary));
        b.campoLocalizador.getRoot().setOnClickListener(v -> pedirTexto(R.string.localizador,
                TextUtils.join(", ", parada.getLocalizadores()), InputType.TYPE_CLASS_TEXT, texto -> {
                    List<String> tags = new ArrayList<>();
                    for (String t : texto.split(",")) if (!t.trim().isEmpty()) tags.add(t.trim());
                    parada.setLocalizadores(tags);
                    guardar();
                    renderTextos();
                }));

        // Paquetes
        b.btnMenos.setOnClickListener(v -> {
            parada.setNumPaquetes(parada.getNumPaquetes() - 1);
            guardar();
            renderTextos();
        });
        b.btnMas.setOnClickListener(v -> {
            parada.setNumPaquetes(parada.getNumPaquetes() + 1);
            guardar();
            renderTextos();
        });

        // Orden / Tipo
        switch (parada.getOrden()) {
            case PRIMERA: b.grupoOrden.check(R.id.chip_primera); break;
            case ULTIMA: b.grupoOrden.check(R.id.chip_ultima); break;
            default: b.grupoOrden.check(R.id.chip_auto);
        }
        b.grupoOrden.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            parada.setOrden(id == R.id.chip_primera ? Parada.Orden.PRIMERA
                    : id == R.id.chip_ultima ? Parada.Orden.ULTIMA : Parada.Orden.AUTOMATICO);
            guardar();
        });
        b.grupoTipo.check(parada.getTipo() == Parada.Tipo.RECOGIDA ? R.id.chip_recogida : R.id.chip_entrega);
        b.grupoTipo.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            parada.setTipo(ids.get(0) == R.id.chip_recogida ? Parada.Tipo.RECOGIDA : Parada.Tipo.ENTREGA);
            guardar();
        });

        // Hora de llegada / Tiempo en parada
        b.campoHora.icono.setImageResource(R.drawable.ic_clock);
        b.campoHora.etiqueta.setText(R.string.arrival_time);
        b.campoHora.valor.setText(R.string.any_time);
        b.campoHora.getRoot().setBackground(null); // solo informa: el valor en gris y sin fondo pulsable
        b.campoTiempo.icono.setImageResource(R.drawable.ic_timer);
        b.campoTiempo.etiqueta.setText(R.string.stop_time);
        b.campoTiempo.valor.setTextColor(color(R.color.primary));
        b.campoTiempo.getRoot().setOnClickListener(v -> {
            String[] opciones = new String[TIEMPOS_MIN.length];
            for (int i = 0; i < TIEMPOS_MIN.length; i++) opciones[i] = getString(R.string.minutes_format, TIEMPOS_MIN[i]);
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.stop_time)
                    .setItems(opciones, (d, which) -> {
                        parada.setTiempoEnParadaMin(TIEMPOS_MIN[which]);
                        guardar();
                        renderTextos();
                    }).show();
        });

        // Acciones extra
        b.accionDireccion.etiqueta.setText(R.string.change_address);
        b.accionDireccion.getRoot().setOnClickListener(v -> cambiarDireccion());
        b.accionDuplicar.etiqueta.setText(R.string.duplicate_stop);
        b.accionDuplicar.getRoot().setOnClickListener(v -> {
            guardar();
            vm.duplicarParada(paradaId);
            Toast.makeText(requireContext(), R.string.stop_duplicated, Toast.LENGTH_SHORT).show();
            volver();
        });

        renderTextos();
    }

    private void renderTextos() {
        b.direccion.setText(parada.getDireccion());
        b.txtDestinatario.setText(TextUtils.isEmpty(parada.getDestinatario())
                ? getString(R.string.recipient_none) : parada.getDestinatario());
        boolean hayTelefono = Contacto.tieneTelefono(parada);
        b.txtTelefono.setText(hayTelefono ? parada.getTelefono() : getString(R.string.phone_none));
        b.btnLlamar.setVisibility(hayTelefono ? View.VISIBLE : View.GONE);
        b.btnWhatsapp.setVisibility(hayTelefono ? View.VISIBLE : View.GONE);
        b.zona.setText(parada.getZona());
        String codigo = parada.getCodigoPuerta();
        b.txtCodigo.setText(TextUtils.isEmpty(codigo) ? getString(R.string.door_code_none) : getString(R.string.door_code, codigo));
        String nota = parada.getNota();
        b.txtNota.setText(TextUtils.isEmpty(nota) ? getString(R.string.note_placeholder) : nota);
        b.txtNota.setTextColor(color(TextUtils.isEmpty(nota) ? R.color.muted : R.color.primary));
        b.campoLocalizador.valor.setText(parada.getLocalizadores().isEmpty()
                ? getString(R.string.localizador_empty) : TextUtils.join(", ", parada.getLocalizadores()));
        b.txtPaquetes.setText(String.valueOf(parada.getNumPaquetes()));
        b.campoTiempo.valor.setText(getString(R.string.minutes_format, parada.getTiempoEnParadaMin()));
    }

    private void cambiarDireccion() {
        pedirTexto(R.string.change_address, parada.getDireccion(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS, texto -> {
                    if (texto.isEmpty()) return;
                    if (parada.tieneCoordenadas() && EtiquetaParser.mismoPortal(parada.getDireccion(), texto)) {
                        // Solo cambia el piso o la puerta: el punto del mapa sigue siendo el bueno
                        aplicarDireccion(texto, parada.getZona(), parada.getLatitud(), parada.getLongitud());
                        Toast.makeText(requireContext(), R.string.address_updated, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Context app = requireContext().getApplicationContext();
                    Toast.makeText(app, R.string.searching_address, Toast.LENGTH_SHORT).show();
                    vm.buscarDireccion(texto, null,
                            resultados -> {
                                if (b == null) {
                                    Toast.makeText(app, R.string.address_not_changed, Toast.LENGTH_LONG).show();
                                } else if (resultados.isEmpty()) {
                                    // Guardar borra las coordenadas: las viejas llevarían a la dirección anterior
                                    new MaterialAlertDialogBuilder(requireContext())
                                            .setTitle(texto)
                                            .setMessage(R.string.address_not_found_confirm)
                                            .setNegativeButton(R.string.cancel, null)
                                            .setPositiveButton(R.string.save, (d, w) -> aplicarDireccion(texto, "", null, null))
                                            .show();
                                } else if (resultados.size() == 1) {
                                    confirmarDireccion(resultados.get(0), texto, true);
                                } else {
                                    elegirDireccion(resultados, texto);
                                }
                            });
                });
    }

    /** Varias coincidencias: el repartidor elige, con la distancia a su zona a la vista. */
    private void elegirDireccion(List<GeocoderUtils.Resultado> resultados, String escrita) {
        String[] opciones = new String[resultados.size()];
        for (int i = 0; i < resultados.size(); i++) {
            GeocoderUtils.Resultado r = resultados.get(i);
            double km = distanciaAZona(r);
            opciones[i] = km > 1 ? getString(R.string.address_option_far, r.lineaCompleta(), Formatos.km(km)) : r.lineaCompleta();
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.choose_address_hint)
                .setItems(opciones, (d, which) -> confirmarDireccion(resultados.get(which), escrita, false))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Pide confirmación si cae muy lejos o si es la única coincidencia y está en otro municipio. */
    private void confirmarDireccion(GeocoderUtils.Resultado r, String escrita, boolean unica) {
        double km = distanciaAZona(r);
        if (unica && vm.esDudosa(r, escrita, null)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.check_address)
                    .setMessage(getString(R.string.check_address_message,
                            km > 1 ? getString(R.string.address_option_far, r.lineaCompleta(), Formatos.km(km)) : r.lineaCompleta()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.address_is_right, (d, w) -> usarDireccion(r, escrita))
                    .show();
        } else if (km > GeocoderUtils.LEJOS_KM) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.choose_address)
                    .setMessage(getString(R.string.address_far_warning, Formatos.km(km)))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.change_anyway, (d, w) -> usarDireccion(r, escrita))
                    .show();
        } else {
            usarDireccion(r, escrita);
        }
    }

    private void usarDireccion(GeocoderUtils.Resultado r, String escrita) {
        aplicarDireccion(escrita, r.zona(), r.lat(), r.lon());
        Toast.makeText(requireContext(), R.string.address_updated, Toast.LENGTH_SHORT).show();
    }

    private double distanciaAZona(GeocoderUtils.Resultado r) {
        double[] centro = vm.centroZona();
        return centro == null ? 0 : DistanciaUtils.kmEntre(centro[0], centro[1], r.lat(), r.lon());
    }

    /** Texto y coordenadas cambian siempre juntos. Se guarda lo escrito para no perder piso y puerta. */
    private void aplicarDireccion(String direccion, String zona, @Nullable Double lat, @Nullable Double lon) {
        parada.setDireccion(direccion);
        parada.setZona(zona);
        parada.setLatitud(lat);
        parada.setLongitud(lon);
        guardar();
        renderTextos();
    }

    private interface TextoCallback {
        void onTexto(String texto);
    }

    private void pedirTexto(int titulo, @Nullable String actual, int inputType, TextoCallback cb) {
        DialogTextoBinding d = DialogTextoBinding.inflate(getLayoutInflater());
        d.campo.setHint(getString(titulo));
        d.entrada.setInputType(inputType);
        d.entrada.setText(actual == null ? "" : actual);
        d.entrada.setSelection(d.entrada.length());
        d.entrada.requestFocus();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(titulo)
                .setView(d.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    CharSequence t = d.entrada.getText();
                    cb.onTexto(t == null ? "" : t.toString().trim());
                })
                .show()
                .setCanceledOnTouchOutside(false);
    }

    private void guardar() {
        vm.actualizarParada(parada);
        // El repositorio puede reordenar la lista; la copia de trabajo sigue siendo válida (mismo id).
    }

    private void volver() {
        NavHostFragment.findNavController(this).navigateUp();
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
