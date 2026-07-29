package com.example.smartroute.util;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import com.example.smartroute.models.RutaCalculada;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cliente del enrutador OSRM (proyecto OpenStreetMap, sin API key): calcula la ruta por carretera
 * entre varios waypoints con las maniobras de cada tramo. Uso ligero: una petición por cambio de ruta.
 */
public final class EnrutadorOsrm {

    public interface Callback {
        void onResultado(@Nullable RutaCalculada ruta);
    }

    private static final String TAG = "EnrutadorOsrm";
    /** Se prueban en orden; el primero es el de openstreetmap.org (el que usa su web). */
    private static final String[] BASES = {
            "https://routing.openstreetmap.de/routed-car/",
            "https://router.project-osrm.org/"};
    /** Máximo de puntos por petición de tiempos (comprobado con 100 en los dos servidores). */
    public static final int MAX_PUNTOS = 100;
    private static final double SIN_CAMINO_S = 1e6;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    private EnrutadorOsrm() {
    }

    /**
     * @param waypoints   pares {lat, lon} en orden de visita (mínimo 2)
     * @param desdeOrigen true si el primer waypoint es la posición actual del repartidor
     * @param firma       identificador del conjunto de paradas (se guarda en el resultado)
     */
    public static void calcular(List<double[]> waypoints, boolean desdeOrigen, String firma, String userAgent, Callback cb) {
        if (waypoints.size() < 2) {
            cb.onResultado(null);
            return;
        }
        StringBuilder coords = new StringBuilder();
        for (double[] w : waypoints) {
            if (coords.length() > 0) coords.append(';');
            coords.append(String.format(Locale.US, "%.6f,%.6f", w[1], w[0])); // OSRM usa lon,lat
        }
        final String query = coords + "?overview=false&steps=true&annotations=false";
        final Handler main = new Handler(Looper.getMainLooper()); // creado aquí para que la clase sea usable en tests JVM
        EXEC.execute(() -> {
            RutaCalculada resultado = null;
            for (String base : BASES) {
                try {
                    String json = descargar(base + "route/v1/driving/" + query, userAgent);
                    if (json != null) {
                        resultado = parsear(json, desdeOrigen, firma);
                        if (resultado != null) break;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Fallo con " + base + ": " + e.getMessage());
                }
            }
            final RutaCalculada r = resultado;
            main.post(() -> cb.onResultado(r));
        });
    }

    @Nullable
    private static String descargar(String url, String userAgent) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            con.setRequestProperty("User-Agent", userAgent);
            con.setRequestProperty("Accept", "application/json");
            if (con.getResponseCode() != 200) {
                Log.w(TAG, "HTTP " + con.getResponseCode() + " de " + url);
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
                String linea;
                while ((linea = r.readLine()) != null) sb.append(linea);
            }
            return sb.toString();
        } finally {
            con.disconnect();
        }
    }

    /**
     * Construye la geometría concatenando la de cada paso (así se conoce el índice exacto de cada
     * maniobra y de cada tramo). Público solo para pruebas.
     */
    @Nullable
    static RutaCalculada parsear(String json, boolean desdeOrigen, String firma) throws JSONException {
        JSONObject raiz = new JSONObject(json);
        if (!"Ok".equals(raiz.optString("code"))) return null;
        if (!raiz.has("routes")) return null;
        JSONArray rutas = raiz.getJSONArray("routes");
        if (rutas.length() == 0) return null;
        JSONObject ruta = rutas.getJSONObject(0);

        List<Double> lats = new ArrayList<>();
        List<Double> lons = new ArrayList<>();
        List<RutaCalculada.Tramo> tramos = new ArrayList<>();
        JSONArray legs = ruta.getJSONArray("legs");
        for (int l = 0; l < legs.length(); l++) {
            JSONObject leg = legs.getJSONObject(l);
            int inicioTramo = Math.max(0, lats.size() - 1);
            List<RutaCalculada.Paso> pasos = new ArrayList<>();
            JSONArray steps = leg.getJSONArray("steps");
            for (int s = 0; s < steps.length(); s++) {
                JSONObject step = steps.getJSONObject(s);
                JSONObject man = step.getJSONObject("maneuver");
                JSONArray loc = man.getJSONArray("location");
                List<double[]> puntos = decodificarPolyline(step.optString("geometry", ""));
                int indicePaso = lats.size();
                for (double[] p : puntos) {
                    if (!lats.isEmpty() && lats.get(lats.size() - 1).doubleValue() == p[0] && lons.get(lons.size() - 1).doubleValue() == p[1]) continue;
                    lats.add(p[0]);
                    lons.add(p[1]);
                }
                if (indicePaso >= lats.size()) indicePaso = Math.max(0, lats.size() - 1);
                pasos.add(new RutaCalculada.Paso(man.optString("type"), man.has("modifier") ? man.optString("modifier") : null,
                        step.optString("name", ""), man.optInt("exit", 0), step.optDouble("distance", 0),
                        step.optDouble("duration", 0), loc.getDouble(1), loc.getDouble(0), indicePaso));
            }
            int finTramo = Math.max(0, lats.size() - 1);
            tramos.add(new RutaCalculada.Tramo(leg.optDouble("distance", 0), leg.optDouble("duration", 0), inicioTramo, finTramo, pasos));
        }
        if (lats.size() < 2) return null;

        double[] la = new double[lats.size()], lo = new double[lons.size()], acum = new double[lats.size()];
        for (int i = 0; i < la.length; i++) {
            la[i] = lats.get(i);
            lo[i] = lons.get(i);
            acum[i] = i == 0 ? 0 : acum[i - 1] + DistanciaUtils.kmEntre(la[i - 1], lo[i - 1], la[i], lo[i]) * 1000;
        }
        return new RutaCalculada(la, lo, acum, ruta.optDouble("distance", 0), ruta.optDouble("duration", 0), tramos, desdeOrigen, firma);
    }

    // ------------------------------------------------------------------ orden óptimo

    public interface CallbackOrden {
        /** @param posiciones posición de visita de cada waypoint enviado, o null si no hubo respuesta */
        void onResultado(@Nullable int[] posiciones);
    }

    /**
     * Pide a OSRM los tiempos en coche entre todos los puntos (con sentidos únicos y giros prohibidos)
     * y calcula aquí el orden. El servicio {@code trip} lo da hecho, pero con 15 paradas salía un 15 %
     * más largo.
     *
     * @param waypoints pares {lat, lon}; el primero es la salida
     * @param conMeta   true si el último es donde tiene que acabar la ruta
     */
    public static void optimizar(List<double[]> waypoints, boolean conMeta, String userAgent, CallbackOrden cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        StringBuilder coords = new StringBuilder();
        for (double[] w : waypoints) {
            if (coords.length() > 0) coords.append(';');
            coords.append(String.format(Locale.US, "%.6f,%.6f", w[1], w[0])); // OSRM usa lon,lat
        }
        EXEC.execute(() -> {
            int[] posiciones = null;
            for (String base : BASES) {
                try {
                    String json = descargar(base + "table/v1/driving/" + coords, userAgent);
                    double[][] tiempos = json == null ? null : parsearTabla(json, waypoints.size());
                    if (tiempos == null) continue;
                    int[] orden = OrdenOptimo.calcular(tiempos, conMeta);
                    posiciones = new int[orden.length];
                    for (int i = 0; i < orden.length; i++) posiciones[orden[i]] = i;
                    break;
                } catch (Exception e) {
                    Log.w(TAG, "Fallo optimizando con " + base + ": " + e.getMessage());
                }
            }
            final int[] r = posiciones;
            main.post(() -> cb.onResultado(r));
        });
    }

    /** Segundos de cada punto a cada punto; null si OSRM no respondió Ok (TooBig…) o faltan filas. */
    @Nullable
    static double[][] parsearTabla(String json, int n) throws JSONException {
        JSONObject raiz = new JSONObject(json);
        JSONArray filas = raiz.optJSONArray("durations");
        if (!"Ok".equals(raiz.optString("code")) || filas == null || filas.length() != n) return null;
        double[][] t = new double[n][n];
        for (int i = 0; i < n; i++) {
            JSONArray fila = filas.getJSONArray(i);
            if (fila.length() != n) return null;
            // null = no hay camino por carretera: se evita, sin descartar el resto
            for (int j = 0; j < n; j++) t[i][j] = fila.isNull(j) ? SIN_CAMINO_S : fila.getDouble(j);
        }
        return t;
    }

    /** Decodifica una polyline de Google/OSRM (precisión 1e-5) a pares {lat, lon}. */
    static List<double[]> decodificarPolyline(String s) {
        List<double[]> out = new ArrayList<>();
        int i = 0, lat = 0, lon = 0, n = s.length();
        while (i < n) {
            int b, shift = 0, result = 0;
            do {
                b = s.charAt(i++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20 && i < n);
            lat += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
            shift = 0;
            result = 0;
            do {
                b = s.charAt(i++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20 && i < n);
            lon += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
            out.add(new double[]{lat / 1e5, lon / 1e5});
        }
        return out;
    }
}
