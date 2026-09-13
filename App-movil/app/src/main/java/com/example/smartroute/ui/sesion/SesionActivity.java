package com.example.smartroute.ui.sesion;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.smartroute.MainActivity;
import com.example.smartroute.R;
import com.example.smartroute.SmartRouteApp;
import com.example.smartroute.databinding.ActivitySesionBinding;
import com.example.smartroute.databinding.DialogCrearUsuarioBinding;
import com.example.smartroute.models.Usuario;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Selector de repartidor: cada perfil tiene sus rutas, su historial y su tarifa. */
public class SesionActivity extends AppCompatActivity implements UsuarioAdapter.Listener {

    private ActivitySesionBinding b;
    private UsuarioAdapter adapter;
    private SmartRouteApp app;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivitySesionBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        app = (SmartRouteApp) getApplication();

        adapter = new UsuarioAdapter(this);
        b.listaUsuarios.setLayoutManager(new LinearLayoutManager(this));
        b.listaUsuarios.setAdapter(adapter);
        b.btnCrearUsuario.setOnClickListener(v -> pedirDatosNuevoUsuario());
        refrescar();
    }

    private void refrescar() {
        app.getUsuarios().sembrarSiVacio();
        adapter.actualizar(app.getUsuarios().listar());
    }

    @Override
    public void onElegir(Usuario u) {
        if (u.getId() == null) return;
        app.cambiarUsuario(u.getId());
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    @Override
    public void onMantenerPulsado(Usuario u) {
        if (u.getId() == null) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_user)
                .setMessage(getString(R.string.delete_user_confirm, u.getNombreCorto()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    app.getUsuarios().borrar(u.getId());
                    // El id puede reutilizarse: que el siguiente no herede la tarifa
                    app.getPreferencias().setTarifaCentimos(u.getId(), 0);
                    refrescar();
                })
                .show();
    }

    private void pedirDatosNuevoUsuario() {
        DialogCrearUsuarioBinding d = DialogCrearUsuarioBinding.inflate(getLayoutInflater());
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.new_user_title)
                .setView(d.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null) // se sobreescribe para no cerrar sin nombre
                .show();
        dialog.setCanceledOnTouchOutside(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String nombre = texto(d.entradaNombre.getText());
            if (TextUtils.isEmpty(nombre)) {
                d.campoNombre.setError(getString(R.string.name_required));
                d.entradaNombre.requestFocus();
                return;
            }
            dialog.dismiss();
            Usuario nuevo = app.getUsuarios().crear(nombre, texto(d.entradaApellido.getText()),
                    texto(d.entradaCiudad.getText()), texto(d.entradaTelefono.getText()));
            Toast.makeText(this, R.string.user_created, Toast.LENGTH_SHORT).show();
            onElegir(nuevo);
        });
    }

    private static String texto(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
