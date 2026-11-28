package com.example.smartroute.ui.perfil;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.example.smartroute.R;
import com.example.smartroute.SmartRouteApp;
import com.example.smartroute.data.Historial;
import com.example.smartroute.data.Preferencias;
import com.example.smartroute.databinding.DialogTextoBinding;
import com.example.smartroute.databinding.FragmentPerfilBinding;
import com.example.smartroute.databinding.RowPerfilBinding;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.Usuario;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.NavegacionExterna;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.function.Consumer;

/** Pantalla Perfil: datos del repartidor, ganancias del día y ajustes de la app. */
public class PerfilFragment extends Fragment {

    private FragmentPerfilBinding b;
    private RutaViewModel vm;
    private Preferencias prefs;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = FragmentPerfilBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);
        prefs = ((SmartRouteApp) requireActivity().getApplication()).getPreferencias();

        b.statEntregas.etiqueta.setText(R.string.stat_deliveries);
        b.statIncidencias.etiqueta.setText(R.string.stat_incidents);
        b.statKm.etiqueta.setText(R.string.stat_km);

        vm.getUsuario().observe(getViewLifecycleOwner(), this::renderUsuario);
        vm.getRuta().observe(getViewLifecycleOwner(), this::renderEstadisticas);

        b.btnResumen.setOnClickListener(v -> {
            // Un doble toque llega cuando ya se está en el resumen: navegar otra vez cerraría la app
            NavController nav = NavHostFragment.findNavController(this);
            if (nav.getCurrentDestination() != null && nav.getCurrentDestination().getId() == R.id.perfilFragment) {
                nav.navigate(R.id.action_perfil_to_resumen);
            }
        });

        configurarGanancias();
        configurarTema();
        configurarNavegador();
        configurarInterruptores();

        configurarFila(b.filaSesion, R.drawable.ic_log_out, R.string.logout, "", false);
        b.filaSesion.icono.setImageTintList(ColorStateList.valueOf(color(R.color.error)));
        b.filaSesion.getRoot().setOnClickListener(v -> confirmarCerrarSesion());
    }

    // ---- Ganancias ----

    private void configurarGanancias() {
        b.filaGanancias.icono.setImageResource(R.drawable.ic_euro);
        b.filaGanancias.icono.setImageTintList(ColorStateList.valueOf(color(R.color.success)));
        b.filaGanancias.titulo.setText(R.string.earnings);
        b.filaGanancias.interruptor.setVisibility(View.GONE);
        b.filaGanancias.getRoot().setOnClickListener(v -> pedirTarifa());
        renderGanancias();
    }

    /** "Hoy: 12 entregas × 0,85 €" con el total en el hueco del chevron. */
    private void renderGanancias() {
        int entregas = vm.getHistorial().entregasHoy(); // todas las rutas del día, no solo la abierta
        int tarifa = prefs.getTarifaCentimos(vm.usuarioId());
        if (tarifa <= 0) {
            b.filaGanancias.subtitulo.setText(R.string.earnings_setup);
            b.filaGanancias.titulo.setText(R.string.earnings);
            return;
        }
        double total = entregas * tarifa / 100.0;
        b.filaGanancias.titulo.setText(getString(R.string.euros, String.format(Formatos.ES, "%.2f", total)));
        b.filaGanancias.subtitulo.setText(getResources().getQuantityString(R.plurals.earnings_sub, entregas, entregas,
                String.format(Formatos.ES, "%.2f", tarifa / 100.0)));
    }

    private void pedirTarifa() {
        DialogTextoBinding d = DialogTextoBinding.inflate(getLayoutInflater());
        // El teclado decimal de Android solo admite el punto: "0,85" acababa siendo 85 €
        d.entrada.setKeyListener(DigitsKeyListener.getInstance("0123456789,."));
        d.entrada.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        d.campo.setHint(getString(R.string.rate_hint));
        int actual = prefs.getTarifaCentimos(vm.usuarioId());
        if (actual > 0) d.entrada.setText(String.format(Formatos.ES, "%.2f", actual / 100.0));
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rate_dialog_title)
                .setView(d.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null) // se sobreescribe para no cerrar con un importe inválido
                .show();
        dialog.setCanceledOnTouchOutside(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int centimos = Formatos.tarifaCentimos(String.valueOf(d.entrada.getText()));
            if (centimos < 0) {
                d.campo.setError(getString(R.string.rate_invalid));
                return;
            }
            prefs.setTarifaCentimos(vm.usuarioId(), centimos);
            renderGanancias();
            if (actual > 0 && centimos == 0) Toast.makeText(requireContext(), R.string.rate_removed, Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
    }

    // ---- Tema ----

    /**
     * Selector de tres opciones. Antes era un interruptor que dejaba el tema fijado y no había forma
     * evidente de volver a seguir al sistema.
     */
    private void configurarTema() {
        b.filaTema.icono.setImageResource(R.drawable.ic_sun_moon);
        b.filaTema.icono.setImageTintList(ColorStateList.valueOf(color(R.color.primary)));
        b.filaTema.titulo.setText(R.string.theme);
        b.filaTema.interruptor.setVisibility(View.GONE);
        b.filaTema.chevron.setVisibility(View.VISIBLE);
        renderTema();
        b.filaTema.getRoot().setOnClickListener(v -> {
            String[] opciones = {getString(R.string.theme_auto), getString(R.string.theme_light), getString(R.string.theme_dark)};
            Preferencias.Tema actual = prefs.getTema();
            int seleccion = actual == Preferencias.Tema.AUTOMATICO ? 0 : actual == Preferencias.Tema.CLARO ? 1 : 2;
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.theme)
                    .setSingleChoiceItems(opciones, seleccion, (dialog, which) -> {
                        prefs.setTema(which == 0 ? Preferencias.Tema.AUTOMATICO
                                : which == 1 ? Preferencias.Tema.CLARO : Preferencias.Tema.OSCURO);
                        dialog.dismiss();
                        renderTema(); // si el modo no cambia, la Activity no se recrea: refrescamos el texto
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void renderTema() {
        Preferencias.Tema t = prefs.getTema();
        b.filaTema.subtitulo.setText(t == Preferencias.Tema.AUTOMATICO ? R.string.theme_auto
                : t == Preferencias.Tema.CLARO ? R.string.theme_light : R.string.theme_dark);
    }

    // ---- App de navegación ----

    private void configurarNavegador() {
        configurarFila(b.filaNavegador, R.drawable.ic_navigation, R.string.navigate_with,
                getString(NavegacionExterna.nombreApp(requireContext())), false);
        b.filaNavegador.getRoot().setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.navigate_with)
                .setSingleChoiceItems(new String[]{getString(R.string.open_in_google_maps), getString(R.string.waze)},
                        prefs.isWaze() ? 1 : 0, (dialog, which) -> {
                            prefs.setWaze(which == 1);
                            dialog.dismiss();
                            b.filaNavegador.subtitulo.setText(NavegacionExterna.nombreApp(requireContext()));
                        })
                .setNegativeButton(R.string.cancel, null)
                .show());
    }

    // ---- Interruptores ----

    private void configurarInterruptores() {
        configurarInterruptor(b.filaPantalla, R.drawable.ic_screen, R.string.keep_screen_on, R.string.keep_screen_on_sub,
                prefs.isPantallaEncendida(), prefs::setPantallaEncendida);
        configurarInterruptor(b.filaReoptimizar, R.drawable.ic_rotate_ccw, R.string.reoptimize_auto,
                R.string.reoptimize_auto_sub, prefs.isReoptimizar(), prefs::setReoptimizar);
    }

    private void configurarInterruptor(RowPerfilBinding fila, int icono, int titulo, int subtitulo,
                                       boolean valor, Consumer<Boolean> alCambiar) {
        configurarFila(fila, icono, titulo, getString(subtitulo), true);
        fila.interruptor.setChecked(valor);
        fila.interruptor.setOnCheckedChangeListener((btn, checked) -> alCambiar.accept(checked));
        fila.getRoot().setOnClickListener(v -> fila.interruptor.toggle());
    }

    // ---- Común ----

    private void configurarFila(RowPerfilBinding fila, int icono, int titulo, String subtitulo, boolean conSwitch) {
        fila.icono.setImageResource(icono);
        fila.titulo.setText(titulo);
        fila.subtitulo.setText(subtitulo);
        fila.interruptor.setVisibility(conSwitch ? View.VISIBLE : View.GONE);
        fila.chevron.setVisibility(conSwitch ? View.GONE : View.VISIBLE);
    }

    private void renderUsuario(Usuario u) {
        if (u == null) return;
        b.avatar.setText(u.getIniciales());
        b.nombre.setText(u.getNombreCorto());
        b.rol.setText(getString(R.string.role_city, u.getCiudad()));
        b.filaSesion.subtitulo.setText(u.getNombreCorto());
    }

    /** Cierra sesión y vuelve al selector; la tarea se reinicia para no reutilizar el repositorio. */
    private void confirmarCerrarSesion() {
        Usuario u = vm.usuarioActual();
        String nombre = u == null ? "" : u.getNombreCorto();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.logout)
                .setMessage(getString(R.string.logout_confirm, nombre))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.logout, (d, w) -> {
                    requireContext().stopService(new android.content.Intent(requireContext(),
                            com.example.smartroute.service.GpsTrackingService.class));
                    ((SmartRouteApp) requireActivity().getApplication()).cerrarSesion();
                    startActivity(new android.content.Intent(requireContext(),
                            com.example.smartroute.ui.sesion.SesionActivity.class)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                    | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    requireActivity().finish();
                })
                .show();
    }

    /** Estadísticas acumuladas reales (historial de jornadas), no solo la ruta de hoy. */
    private void renderEstadisticas(Ruta r) {
        if (r == null) return;
        Historial h = vm.getHistorial();
        b.statEntregas.valor.setText(String.valueOf(h.totalEntregas()));
        b.statIncidencias.valor.setText(String.valueOf(h.totalIncidencias()));
        b.statKm.valor.setText(getString(R.string.km_value, Formatos.km(h.totalKm())));
        renderGanancias();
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
