package com.example.smartroute.ui.rutas;

import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.smartroute.R;
import com.example.smartroute.databinding.DialogCrearRutaBinding;
import com.example.smartroute.databinding.DialogTextoBinding;
import com.example.smartroute.databinding.FragmentRutasBinding;
import com.example.smartroute.models.FichaRuta;
import com.example.smartroute.models.Usuario;
import com.example.smartroute.viewmodel.RutaViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** Las rutas guardadas: abrir, crear, renombrar, duplicar y borrar. */
public class RutasFragment extends Fragment implements RutaAdapter.Listener {

    private FragmentRutasBinding b;
    private RutaViewModel vm;
    private RutaAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        b = FragmentRutasBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        vm = new ViewModelProvider(requireActivity()).get(RutaViewModel.class);
        adapter = new RutaAdapter(this);
        b.listaRutas.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.listaRutas.setAdapter(adapter);
        b.btnNuevaRuta.setOnClickListener(v -> pedirNombreNuevaRuta());
        vm.getRutas().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(List<FichaRuta> rutas) {
        if (b == null) return;
        adapter.actualizar(rutas, vm.rutaActivaId());
        boolean vacia = rutas == null || rutas.isEmpty();
        b.listaVacia.setVisibility(vacia ? View.VISIBLE : View.GONE);
        b.listaRutas.setVisibility(vacia ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onAbrir(FichaRuta f) {
        if (f.getId() == null) return;
        if (!vm.abrirRuta(f.getId())) {
            Toast.makeText(requireContext(), R.string.route_open_error, Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(requireContext(), getString(R.string.route_opened, f.getNombre()), Toast.LENGTH_SHORT).show();
        volver();
    }

    /** Con id explícito: un doble toque no llega a sacar también la pantalla de la ruta. */
    private void volver() {
        NavHostFragment.findNavController(this).popBackStack(R.id.rutasFragment, true);
    }

    @Override
    public void onMenu(FichaRuta f, View anchor) {
        if (f.getId() == null) return;
        final long id = f.getId();
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenuInflater().inflate(R.menu.ruta_item, menu.getMenu());
        menu.setOnMenuItemClickListener(item -> {
            int opcion = item.getItemId();
            if (opcion == R.id.menu_ruta_abrir) {
                onAbrir(f);
            } else if (opcion == R.id.menu_ruta_renombrar) {
                pedirTexto(R.string.rename_route, f.getNombre(), nombre -> {
                    if (!TextUtils.isEmpty(nombre)) vm.renombrarRuta(id, nombre);
                });
            } else if (opcion == R.id.menu_ruta_duplicar) {
                vm.duplicarRuta(id, getString(R.string.route_copy_suffix));
                Toast.makeText(requireContext(), R.string.route_duplicated, Toast.LENGTH_SHORT).show();
            } else if (opcion == R.id.menu_ruta_borrar) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.delete)
                        .setMessage(getString(f.isIniciada()
                                ? R.string.delete_active_route_confirm : R.string.delete_route_confirm, f.getNombre()))
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            vm.borrarRuta(id);
                            Toast.makeText(requireContext(), R.string.route_deleted, Toast.LENGTH_SHORT).show();
                        })
                        .show();
            }
            return true;
        });
        menu.show();
    }

    /**
     * Crear ruta pide solo dos cosas: como se llama y en que ciudad. La ciudad no es adorno: sesga
     * el geocodificado, y sin ella una direccion como "calle de los pescadores 10" se va a la otra
     * punta del pais.
     */
    private void pedirNombreNuevaRuta() {
        Usuario u = vm.usuarioActual();
        int siguiente = (vm.getRutas().getValue() == null ? 0 : vm.getRutas().getValue().size()) + 1;
        DialogCrearRutaBinding d = DialogCrearRutaBinding.inflate(getLayoutInflater());
        d.entradaNombre.setText(getString(R.string.route_default_name, siguiente));
        d.entradaCiudad.setText(u == null || u.getCiudad() == null ? "" : u.getCiudad());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.new_route_title)
                .setView(d.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.create, (dialog, w) -> {
                    String nombre = texto(d.entradaNombre);
                    if (TextUtils.isEmpty(nombre)) {
                        nombre = getString(R.string.route_default_name, siguiente);
                    }
                    vm.crearRuta(nombre, texto(d.entradaCiudad));
                    Toast.makeText(requireContext(), R.string.route_created, Toast.LENGTH_SHORT).show();
                    volver();
                })
                .show()
                .setCanceledOnTouchOutside(false);
    }

    private static String texto(android.widget.EditText e) {
        CharSequence t = e.getText();
        return t == null ? "" : t.toString().trim();
    }

    private interface TextoCallback {
        void onTexto(String texto);
    }

    private void pedirTexto(int titulo, @Nullable String actual, TextoCallback cb) {
        DialogTextoBinding d = DialogTextoBinding.inflate(getLayoutInflater());
        d.entrada.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        d.entrada.setText(actual == null ? "" : actual);
        d.entrada.setSelectAllOnFocus(true); // escribir sustituye; tocar deja editar
        d.entrada.requestFocus();
        d.campo.setHint(getString(R.string.route_name));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(titulo)
                .setView(d.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, w) -> {
                    CharSequence t = d.entrada.getText();
                    cb.onTexto(t == null ? "" : t.toString().trim());
                })
                .show()
                .setCanceledOnTouchOutside(false);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}