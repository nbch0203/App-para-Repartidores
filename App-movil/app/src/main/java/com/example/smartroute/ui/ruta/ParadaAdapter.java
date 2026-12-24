package com.example.smartroute.ui.ruta;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.smartroute.R;
import com.example.smartroute.databinding.ItemParadaBinding;
import com.example.smartroute.models.EstadoParada;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.util.DistanciaUtils;
import com.example.smartroute.util.Formatos;
import com.example.smartroute.util.GeocoderUtils;
import com.example.smartroute.util.MarcadorUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Lista de paradas del bottom sheet (StopRow del prototipo). */
public class ParadaAdapter extends ListAdapter<ParadaAdapter.Item, ParadaAdapter.VH> {

    public interface Listener {
        void onParadaClick(long paradaId);

        void onReiniciar(long paradaId);
    }

    /** Fila inmutable: permite a DiffUtil detectar cambios aunque el modelo se mute in situ. */
    public static final class Item {
        final long id;
        final int indice;      // posición en la ruta completa (0 = primera)
        final String direccion;
        final String zona;
        final String hora;
        final EstadoParada estado;
        final int etiquetaIncidencia; // @StringRes o 0
        final boolean ultima;
        final int etiquetaAviso;      // @StringRes o 0: sin ubicación, o muy alejada del resto (posible error)

        Item(long id, int indice, String direccion, String zona, String hora, EstadoParada estado,
             int etiquetaIncidencia, boolean ultima, int etiquetaAviso) {
            this.id = id;
            this.indice = indice;
            this.direccion = direccion;
            this.zona = zona;
            this.hora = hora;
            this.estado = estado;
            this.etiquetaIncidencia = etiquetaIncidencia;
            this.ultima = ultima;
            this.etiquetaAviso = etiquetaAviso;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Item)) return false;
            Item i = (Item) o;
            return id == i.id && indice == i.indice && ultima == i.ultima && etiquetaAviso == i.etiquetaAviso && estado == i.estado
                    && etiquetaIncidencia == i.etiquetaIncidencia
                    && Objects.equals(direccion, i.direccion) && Objects.equals(zona, i.zona)
                    && Objects.equals(hora, i.hora);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, indice, direccion, zona, hora, estado, etiquetaIncidencia, ultima, etiquetaAviso);
        }
    }

    private static final DiffUtil.ItemCallback<Item> DIFF = new DiffUtil.ItemCallback<Item>() {
        @Override
        public boolean areItemsTheSame(@NonNull Item a, @NonNull Item b) {
            return a.id == b.id;
        }

        @Override
        public boolean areContentsTheSame(@NonNull Item a, @NonNull Item b) {
            return a.equals(b);
        }
    };

    private final Listener listener;

    public ParadaAdapter(Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    /** Construye las filas a partir de la ruta aplicando el filtro de búsqueda (vacío = todas). */
    public static List<Item> construir(Ruta ruta, String filtro) {
        List<Parada> ps = ruta.getParadas();
        String f = filtro == null ? "" : filtro.trim().toLowerCase(Locale.ROOT);
        double[] centro = centroRobusto(ps);
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < ps.size(); i++) {
            Parada p = ps.get(i);
            if (!f.isEmpty() && !coincide(p, f)) continue;
            boolean lejos = centro != null && p.tieneCoordenadas()
                    && DistanciaUtils.kmEntre(centro[0], centro[1], p.getLatitud(), p.getLongitud()) > GeocoderUtils.LEJOS_KM;
            int aviso = !p.tieneCoordenadas() ? R.string.stop_no_location_badge : lejos ? R.string.stop_far_badge : 0;
            items.add(new Item(p.getId(), i, p.getDireccion(), p.getZona(), hora(p), p.getEstado(),
                    p.getIncidencia() == null ? 0 : p.getIncidencia().getEtiqueta(), i == ps.size() - 1, aviso));
        }
        return items;
    }

    /** Hora real si ya está hecha; si no, la estimada. */
    static String hora(Parada p) {
        return p.isCompletada() && p.getFechaEstadoMillis() > 0
                ? Formatos.hora(new Date(p.getFechaEstadoMillis())) : p.getHoraEstimada();
    }

    /**
     * Centro de la ruta por mediana de lat/lon: al contrario que la media, no se desplaza por una
     * parada mal geocodificada en otra provincia, que es justo lo que queremos detectar.
     */
    @Nullable
    private static double[] centroRobusto(List<Parada> ps) {
        List<Double> lats = new ArrayList<>(), lons = new ArrayList<>();
        for (Parada p : ps) {
            if (!p.tieneCoordenadas()) continue;
            lats.add(p.getLatitud());
            lons.add(p.getLongitud());
        }
        if (lats.size() < 3) return null; // con muy pocas paradas no hay "normal" que comparar
        Collections.sort(lats);
        Collections.sort(lons);
        return new double[]{lats.get(lats.size() / 2), lons.get(lons.size() / 2)};
    }

    private static boolean coincide(Parada p, String f) {
        return contiene(p.getDireccion(), f) || contiene(p.getZona(), f)
                || contiene(p.getDestinatario(), f) || contiene(p.getCodigo(), f);
    }

    private static boolean contiene(String s, String f) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(f);
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemParadaBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        h.bind(getItem(position));
    }

    class VH extends RecyclerView.ViewHolder {
        private final ItemParadaBinding b;

        VH(ItemParadaBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Item it) {
            int color = MarcadorUtils.colorParada(b.getRoot().getContext(), it.indice);
            boolean hecha = it.estado != EstadoParada.PENDIENTE;

            // Badge: check / alerta / número de color
            int bg;
            b.badgeNum.setVisibility(View.GONE);
            b.badgeIcon.setVisibility(View.VISIBLE);
            if (it.estado == EstadoParada.ENTREGADO) {
                bg = color(R.color.success_bg);
                b.badgeIcon.setImageResource(R.drawable.ic_check_circle);
                b.badgeIcon.setImageTintList(ColorStateList.valueOf(color(R.color.success)));
            } else if (it.estado == EstadoParada.INCIDENCIA) {
                bg = color(R.color.error_bg);
                b.badgeIcon.setImageResource(R.drawable.ic_alert_triangle);
                b.badgeIcon.setImageTintList(ColorStateList.valueOf(color(R.color.error)));
            } else {
                bg = ColorUtils.setAlphaComponent(color, 0x18);
                b.badgeIcon.setVisibility(View.GONE);
                b.badgeNum.setVisibility(View.VISIBLE);
                b.badgeNum.setText(String.valueOf(it.indice + 1));
                b.badgeNum.setTextColor(color(R.color.text)); // la paleta no llega a 4.5:1
            }
            b.badge.setBackgroundTintList(ColorStateList.valueOf(bg));
            b.conector.setVisibility(it.ultima ? View.INVISIBLE : View.VISIBLE);

            b.direccion.setText(it.direccion);
            b.hora.setText(it.hora);
            b.zona.setText(it.zona);
            b.btnReset.setVisibility(hecha ? View.VISIBLE : View.GONE);
            b.chipIncidencia.setVisibility(it.estado == EstadoParada.INCIDENCIA && it.etiquetaIncidencia != 0 ? View.VISIBLE : View.GONE);
            if (it.etiquetaIncidencia != 0) b.txtIncidencia.setText(it.etiquetaIncidencia);
            b.txtEntregado.setVisibility(it.estado == EstadoParada.ENTREGADO ? View.VISIBLE : View.GONE);
            b.chipLejos.setVisibility(it.etiquetaAviso != 0 ? View.VISIBLE : View.GONE);
            if (it.etiquetaAviso != 0) b.txtLejos.setText(it.etiquetaAviso);

            b.fila.setOnClickListener(v -> listener.onParadaClick(it.id));
            b.btnReset.setOnClickListener(v -> listener.onReiniciar(it.id));
        }

        private int color(int res) {
            return ContextCompat.getColor(b.getRoot().getContext(), res);
        }
    }
}
