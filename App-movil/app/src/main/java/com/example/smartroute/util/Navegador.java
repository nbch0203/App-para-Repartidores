package com.example.smartroute.util;

import androidx.annotation.Nullable;

import com.example.smartroute.models.RutaCalculada;

/**
 * Lógica de navegación guiada sobre una {@link RutaCalculada}: proyecta la posición del repartidor
 * en la geometría, decide la siguiente maniobra y calcula lo que queda hasta la próxima parada.
 * Sin dependencias de Android (probable con JUnit).
 */
public final class Navegador {

    /** Distancia a la ruta a partir de la cual se considera que el repartidor se ha desviado. */
    public static final double DESVIO_M = 60;
    /** Radio de llegada a la parada. */
    public static final double LLEGADA_M = 35;

    public static class Estado {
        public int indiceCercano;
        public double distanciaARutaM;
        public int tramo;
        @Nullable
        public RutaCalculada.Paso siguientePaso;
        public double distanciaAPasoM;
        public double restanteTramoM;
        public int restanteTramoMin;
        public boolean llegado;
        public boolean fueraDeRuta;
    }

    private Navegador() {
    }

    /**
     * @param tramoActual tramo (índice de parada pendiente) que se está recorriendo. Solo se busca en
     *                    él: si la ruta pasa dos veces por la misma calle no se salta a otra parada
     */
    public static Estado evaluar(RutaCalculada r, double lat, double lon, int tramoActual) {
        Estado e = new Estado();
        int n = r.numPuntos();
        if (n < 2) return e;
        int tramoIdx = Math.max(0, Math.min(tramoActual, r.tramos.size() - 1));
        int desde = r.tramos.isEmpty() ? 0 : r.tramos.get(tramoIdx).indiceInicio;
        int hasta = r.tramos.isEmpty() ? n - 1 : r.tramos.get(tramoIdx).indiceFin;

        // Punto de la geometría más cercano (distancia a segmentos, en metros, proyección local)
        double mejor = DistanciaUtils.kmEntre(lat, lon, r.lats[desde], r.lons[desde]) * 1000;
        int mejorIdx = desde;
        double cosLat = Math.cos(Math.toRadians(lat));
        for (int i = desde; i < hasta; i++) {
            double d = distanciaASegmentoM(lat, lon, cosLat, r.lats[i], r.lons[i], r.lats[i + 1], r.lons[i + 1]);
            if (d < mejor) {
                mejor = d;
                // índice "alcanzado": el extremo del segmento más cercano al usuario
                double dA = DistanciaUtils.kmEntre(lat, lon, r.lats[i], r.lons[i]);
                double dB = DistanciaUtils.kmEntre(lat, lon, r.lats[i + 1], r.lons[i + 1]);
                mejorIdx = dB < dA ? i + 1 : i;
            }
        }
        e.indiceCercano = mejorIdx;
        e.distanciaARutaM = mejor;
        e.fueraDeRuta = mejor > DESVIO_M;
        e.tramo = tramoIdx;
        if (r.tramos.isEmpty()) return e;

        RutaCalculada.Tramo t = r.tramos.get(e.tramo);
        e.restanteTramoM = r.distanciaEntre(mejorIdx, t.indiceFin);
        e.restanteTramoMin = t.distanciaM > 0
                ? (int) Math.ceil(t.duracionS * (e.restanteTramoM / t.distanciaM) / 60.0)
                : 0;
        double aDestino = DistanciaUtils.kmEntre(lat, lon, r.lats[t.indiceFin], r.lons[t.indiceFin]) * 1000;
        e.llegado = aDestino <= LLEGADA_M;

        // Siguiente maniobra: primer paso del tramo cuyo inicio aún no se ha alcanzado
        for (RutaCalculada.Paso p : t.pasos) {
            if ("depart".equals(p.tipo)) continue;
            if (p.indicePunto > mejorIdx || (p.esLlegada() && p.indicePunto >= mejorIdx)) {
                e.siguientePaso = p;
                e.distanciaAPasoM = r.distanciaEntre(mejorIdx, p.indicePunto);
                break;
            }
        }
        if (e.siguientePaso == null && !t.pasos.isEmpty()) {
            e.siguientePaso = t.pasos.get(t.pasos.size() - 1);
            e.distanciaAPasoM = aDestino;
        }
        return e;
    }

    /** Distancia en metros de un punto a un segmento (proyección equirectangular local). */
    static double distanciaASegmentoM(double lat, double lon, double cosLat,
                                      double lat1, double lon1, double lat2, double lon2) {
        double k = 111320.0; // metros por grado
        double px = (lon - lon1) * k * cosLat, py = (lat - lat1) * k;
        double sx = (lon2 - lon1) * k * cosLat, sy = (lat2 - lat1) * k;
        double len2 = sx * sx + sy * sy;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, (px * sx + py * sy) / len2));
        double dx = px - t * sx, dy = py - t * sy;
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * Llegada por cercanía a la propia parada: el trazado acaba en la calzada, que puede quedar a más
     * de {@link #LLEGADA_M} del portal.
     */
    public static boolean junto(double lat, double lon, double latParada, double lonParada) {
        return DistanciaUtils.kmEntre(lat, lon, latParada, lonParada) * 1000 <= LLEGADA_M;
    }

    /** "1,2 km" / "250 m" */
    public static String formatoDistancia(double metros) {
        if (metros >= 1000) return String.format(Formatos.ES, "%.1f km", metros / 1000);
        return Math.round(metros / 10) * 10 + " m";
    }

    /** Texto de la maniobra en español (equivale a la tarjeta "0.36 km · C. de Meave" del prototipo). */
    public static String instruccion(RutaCalculada.Paso p) {
        String calle = p.calle == null || p.calle.isEmpty() ? "" : p.calle;
        String mod = p.modificador == null ? "" : p.modificador;
        switch (p.tipo) {
            case "arrive":
                // Se muestra desde el último giro, aún en camino: no puede decir "Has llegado"
                return mod.contains("left") ? "Tu destino está a la izquierda"
                        : mod.contains("right") ? "Tu destino está a la derecha" : "Sigue hasta tu destino";
            case "depart":
                return calle.isEmpty() ? "Inicia la ruta" : "Sal por " + calle;
            case "roundabout":
            case "rotary":
            case "roundabout turn":
                return (p.salida > 0 ? "En la rotonda, toma la salida " + p.salida : "Entra en la rotonda") + en(calle);
            case "exit roundabout":
            case "exit rotary":
                return "Sal de la rotonda" + en(calle);
            case "merge":
                return "Incorpórate" + lado(mod) + en(calle);
            case "on ramp":
                return "Toma la incorporación" + lado(mod) + en(calle);
            case "off ramp":
                return "Toma la salida" + lado(mod) + en(calle);
            case "fork":
                return "Mantente" + lado(mod) + en(calle);
            case "end of road":
                return "Al final de la calle, gira" + lado(mod) + en(calle);
            case "continue":
            case "new name":
                if (mod.contains("uturn")) return "Da media vuelta" + en(calle);
                if (mod.contains("left") || mod.contains("right")) return "Gira" + lado(mod) + en(calle);
                return "Continúa" + (calle.isEmpty() ? " recto" : " por " + calle);
            case "turn":
            default:
                if (mod.contains("uturn")) return "Da media vuelta" + en(calle);
                if (mod.equals("straight")) return "Sigue recto" + en(calle);
                return "Gira" + lado(mod) + en(calle);
        }
    }

    private static String lado(String mod) {
        if (mod.contains("sharp left")) return " fuertemente a la izquierda";
        if (mod.contains("sharp right")) return " fuertemente a la derecha";
        if (mod.contains("slight left")) return " ligeramente a la izquierda";
        if (mod.contains("slight right")) return " ligeramente a la derecha";
        if (mod.contains("left")) return " a la izquierda";
        if (mod.contains("right")) return " a la derecha";
        return "";
    }

    private static String en(String calle) {
        return calle.isEmpty() ? "" : " en " + calle;
    }
}
