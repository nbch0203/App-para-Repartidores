package com.example.smartroute.ui.sesion;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.smartroute.databinding.ItemUsuarioBinding;
import com.example.smartroute.models.Usuario;

import java.util.ArrayList;
import java.util.List;

/** Lista de perfiles del selector de sesión. */
public class UsuarioAdapter extends RecyclerView.Adapter<UsuarioAdapter.VH> {

    public interface Listener {
        void onElegir(Usuario u);

        void onMantenerPulsado(Usuario u);
    }

    private final List<Usuario> usuarios = new ArrayList<>();
    private final Listener listener;

    public UsuarioAdapter(Listener listener) {
        this.listener = listener;
    }

    public void actualizar(List<Usuario> nuevos) {
        usuarios.clear();
        if (nuevos != null) usuarios.addAll(nuevos);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemUsuarioBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        h.bind(usuarios.get(position));
    }

    @Override
    public int getItemCount() {
        return usuarios.size();
    }

    class VH extends RecyclerView.ViewHolder {
        private final ItemUsuarioBinding b;

        VH(ItemUsuarioBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Usuario u) {
            b.avatar.setText(u.getIniciales());
            b.nombre.setText(u.getNombreCorto());
            b.ciudad.setText(u.getCiudad());
            b.getRoot().setOnClickListener(v -> listener.onElegir(u));
            b.getRoot().setOnLongClickListener(v -> {
                listener.onMantenerPulsado(u);
                return true;
            });
        }
    }
}
