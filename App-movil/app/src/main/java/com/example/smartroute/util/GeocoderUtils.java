package com.example.smartroute.util;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Geocodificación de direcciones con {@link Geocoder} (gratis, sin API key) en segundo plano.
 * La búsqueda se sesga hacia la zona de la ruta: sin ese sesgo, "calle de los pescadores 10"
 * puede resolverse en otra provincia y arruinar la ruta.
 */
public final class GeocoderUtils {

    /** Radio (grados ≈ 55 km) del área preferente alrededor del centro de la ruta. */
    private static final double MARGEN_GRADOS = 0.5;
    /** A partir de esta distancia al centro de la ruta se avisa al repartidor. */
    public static final double LEJOS_KM = 80;

    /** Sin poder comparar el municipio, a partir de aquí se pregunta antes de dar por buena la dirección. */
    private static final double CERCA_KM = 5;

    /** Una coincidencia de dirección. */
    public static final class Resultado {
        public final Address direccion;

        Resultado(Address direccion) {
            this.direccion = direccion;
        }

        public boolean tieneCoordenadas() {
            return direccion != null && direccion.hasLatitude() && direccion.hasLongitude();
        }

        public double lat() {
            return direccion.getLatitude();
        }

        public double lon() {
            return direccion.getLongitude();
        }

        /** "Calle Mayor 12" (calle + número si los hay). */
        public String calle() {
            if (direccion == null) return "";
            String via = direccion.getThoroughfare();
            String num = direccion.getSubThoroughfare();
            if (via == null) return lineaCompleta();
            return num == null ? via : via + " " + num;
        }

        /** "Centro, 28013" a partir de barrio/localidad + código postal. */
        public String zona() {
            if (direccion == null) return "";
            String barrio = direccion.getSubLocality() != null ? direccion.getSubLocality() : direccion.getLocality();
            String cp = direccion.getPostalCode();
            if (barrio == null && cp == null) return "";
            if (barrio == null) return cp;
            if (cp == null) return barrio;
            return barrio + ", " + cp;
        }

        /** Texto completo tal y como lo devuelve el sistema, para distinguir coincidencias. */
        public String lineaCompleta() {
            if (direccion == null) return "";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i <= direccion.getMaxAddressLineIndex(); i++) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(direccion.getAddressLine(i));
            }
            if (sb.length() == 0) {
                sb.append(calle());
                String ciudad = direccion.getLocality();
                if (ciudad != null) sb.append(", ").append(ciudad);
            }
            return sb.toString();
        }
    }

    public interface Callback {
        void onResultados(List<Resultado> resultados);
    }

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Map<String, double[]> CIUDADES = new ConcurrentHashMap<>();

    private GeocoderUtils() {
    }

    /** Añade la ciudad a la dirección si aún no la menciona (sin distinguir mayúsculas ni acentos). */
    public static String conCiudad(String direccion, @Nullable String ciudad) {
        if (ciudad == null || ciudad.trim().isEmpty()) return direccion;
        if (sinAcentos(direccion).contains(sinAcentos(ciudad.trim()))) return direccion;
        return direccion + ", " + ciudad.trim();
    }

    private static String sinAcentos(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Formatos.ES);
    }

    /**
     * ¿Hay que enseñar la coincidencia antes de aceptarla? "Calle de Toledo 20, Madrid" puede volver
     * como única respuesta en Getafe. Solo se fía del municipio de la ruta o del que se escribió tras
     * la coma: el nombre de la calle no cuenta ("calle Toledo" no es la ciudad de Toledo).
     */
    public static boolean esDudosa(@Nullable String municipio, @Nullable Double kmAlCentro, String escrita,
                                   @Nullable String zona, @Nullable String ciudad) {
        boolean hayCiudad = ciudad != null && !ciudad.trim().isEmpty();
        if (municipio == null || municipio.trim().isEmpty() || (!hayCiudad && !escrita.contains(","))) {
            return kmAlCentro == null || kmAlCentro > CERCA_KM;
        }
        String m = sinAcentos(municipio.trim());
        int coma = escrita.indexOf(',');
        String pedido = (coma < 0 ? "" : escrita.substring(coma)) + ", " + (zona == null ? "" : zona);
        for (String parte : sinAcentos(pedido).split("[,;()]")) {
            if (parte.replaceAll("\\d", "").trim().equals(m)) return false;
        }
        return !hayCiudad || !m.equals(sinAcentos(ciudad.trim())) || pideOtroMunicipio(zona, m);
    }

    /** La etiqueta trae zona con nombre y no es este municipio. */
    private static boolean pideOtroMunicipio(@Nullable String zona, String municipio) {
        String z = zona == null ? "" : sinAcentos(zona).replaceAll("[\\d,]", "").trim();
        return !z.isEmpty() && !z.contains(municipio);
    }

    /** Centro de una ciudad ya localizada, o null si todavía no se ha buscado (o no se encontró). */
    @Nullable
    public static double[] centroDe(@Nullable String ciudad) {
        return ciudad == null ? null : CIUDADES.get(sinAcentos(ciudad.trim()));
    }

    /** Localiza la ciudad en segundo plano y avisa al terminar; el resultado queda en {@link #centroDe}. */
    public static void situarCiudad(Context context, String ciudad, Runnable alTerminar) {
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        EXEC.execute(() -> {
            if (Geocoder.isPresent()) situar(new Geocoder(app, Formatos.ES), ciudad);
            main.post(alTerminar);
        });
    }

    @Nullable
    private static double[] situar(Geocoder g, @Nullable String ciudad) {
        if (ciudad == null || ciudad.trim().isEmpty()) return null;
        double[] centro = centroDe(ciudad);
        if (centro != null) return centro;
        for (Address a : buscarLibre(g, ciudad.trim())) {
            if (!a.hasLatitude() || !a.hasLongitude()) continue;
            centro = new double[]{a.getLatitude(), a.getLongitude()};
            CIUDADES.put(sinAcentos(ciudad.trim()), centro);
            return centro;
        }
        return null;
    }

    /**
     * Busca la dirección primero con su zona (o la ciudad de la ruta) y después sola, y entrega en el
     * hilo principal hasta 6 coincidencias, de la más cercana a la más lejana al centro.
     *
     * @param zona   zona leída de la etiqueta, si la hay: es más precisa que la ciudad de la ruta
     * @param centro centro de la zona de reparto; si es null se usa el de la ciudad
     */
    public static void buscar(Context context, String direccion, @Nullable String zona, @Nullable String ciudad,
                              @Nullable double[] centro, Callback callback) {
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        final String completa = conCiudad(direccion, zona == null || zona.trim().isEmpty() ? ciudad : zona);
        EXEC.execute(() -> {
            List<Resultado> out = new ArrayList<>();
            if (Geocoder.isPresent()) {
                Geocoder g = new Geocoder(app, Formatos.ES);
                double[] c = centro != null ? centro : situar(g, ciudad);
                for (String texto : completa.equals(direccion) ? new String[]{direccion} : new String[]{completa, direccion}) {
                    if (c != null) anadir(out, buscarEnArea(g, texto, c[0], c[1]));
                    anadir(out, buscarLibre(g, texto));
                }
                if (c != null) {
                    Collections.sort(out, (a, b) -> Double.compare(
                            DistanciaUtils.kmEntre(c[0], c[1], a.lat(), a.lon()),
                            DistanciaUtils.kmEntre(c[0], c[1], b.lat(), b.lon())));
                }
            }
            final List<Resultado> res = out.size() > 6 ? new ArrayList<>(out.subList(0, 6)) : out;
            main.post(() -> callback.onResultados(res));
        });
    }

    /** Si no encuentra la calle, el geocodificador devuelve la ciudad entera: eso no es una dirección. */
    private static boolean esSoloCiudad(Address a) {
        String nombre = a.getFeatureName();
        return a.getThoroughfare() == null && (nombre == null || nombre.equals(a.getLocality())
                || nombre.equals(a.getSubAdminArea()) || nombre.equals(a.getAdminArea()) || nombre.equals(a.getPostalCode()));
    }

    private static List<Address> buscarEnArea(Geocoder g, String texto, double lat, double lon) {
        try {
            @SuppressWarnings("deprecation")
            List<Address> r = g.getFromLocationName(texto, 5,
                    lat - MARGEN_GRADOS, lon - MARGEN_GRADOS, lat + MARGEN_GRADOS, lon + MARGEN_GRADOS);
            return r == null ? new ArrayList<>() : r;
        } catch (IOException | IllegalArgumentException e) {
            return new ArrayList<>();
        }
    }

    private static List<Address> buscarLibre(Geocoder g, String texto) {
        try {
            @SuppressWarnings("deprecation")
            List<Address> r = g.getFromLocationName(texto, 5);
            return r == null ? new ArrayList<>() : r;
        } catch (IOException | IllegalArgumentException e) {
            return new ArrayList<>();
        }
    }

    /** Añade evitando duplicados (misma coordenada redondeada). */
    private static void anadir(List<Resultado> destino, List<Address> nuevas) {
        for (Address a : nuevas) {
            if (a == null || !a.hasLatitude() || !a.hasLongitude() || esSoloCiudad(a)) continue;
            boolean repetida = false;
            for (Resultado r : destino) {
                if (Math.abs(r.lat() - a.getLatitude()) < 1e-5 && Math.abs(r.lon() - a.getLongitude()) < 1e-5) {
                    repetida = true;
                    break;
                }
            }
            if (!repetida) destino.add(new Resultado(a));
        }
    }
}
