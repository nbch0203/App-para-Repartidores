package com.example.smartroute.ui.rutas;

import android.content.res.Resources;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.smartroute.R;
import com.example.smartroute.databinding.ItemRutaBinding;
import com.example.smartroute.models.FichaRuta;
import com.example.smartroute.util.Formatos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/** Lista de rutas guardadas del repartidor. */
public class RutaAdapter extends RecyclerView.Adapter<RutaAdapter.VH> {

    public interface Listener {
        void onAbrir(FichaRuta f);

        void onMenu(FichaRuta f, View anchor);
    }

    private final List<FichaRuta> rutas = new ArrayList<>();
    private final Listener listener;
    private long activaId;

    public RutaAdapter(Listener listener) {
        this.listener = listener;
    }

    public void actualizar(List<FichaRuta> nuevas, long activaId) {
        this.activaId = activaId;
        rutas.clear();
        if (nuevas != null) rutas.addAll(nuevas);
        // La activa arriba y después las más recientes
        rutas.sort(Comparator.comparing((FichaRuta f) -> f.getId() != activaId).thenComparing(FichaRuta::getId, Comparator.reverseOrder()));
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemRutaBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        h.bind(rutas.get(position));
    }

    @Override
    public int getItemCount() {
        return rutas.size();
    }

    class VH extends RecyclerView.ViewHolder {
        private final ItemRutaBinding b;

        VH(ItemRutaBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(FichaRuta f) {
            b.nombre.setText(f.getNombre());
            String km = Formatos.km(f.getKm());
            String ciudad = f.getCiudad();
            int n = f.getNumParadas();
            Resources res = b.getRoot().getResources();
            // Con fecha: varias rutas pueden llamarse igual
            String fecha = f.getFechaCreacionMillis() == 0 ? "" : Formatos.fechaCorta(new Date(f.getFechaCreacionMillis())) + " · ";
            b.meta.setText(fecha + (ciudad == null || ciudad.isEmpty()
                    ? res.getQuantityString(R.plurals.route_meta_short, n, n, km)
                    : res.getQuantityString(R.plurals.route_meta_short_city, n, n, km, ciudad)));
            boolean activa = f.getId() != null && f.getId() == activaId;
            b.chipActiva.setVisibility(activa ? View.VISIBLE : View.GONE);
            b.getRoot().setOnClickListener(v -> listener.onAbrir(f));
            b.btnMas.setOnClickListener(v -> listener.onMenu(f, v));
        }
    }
}