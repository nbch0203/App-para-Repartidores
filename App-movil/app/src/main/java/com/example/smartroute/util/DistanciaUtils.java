package com.example.smartroute.util;

import com.example.smartroute.models.Parada;

import java.util.ArrayList;
import java.util.List;

/** Cálculos geográficos sin dependencias de Android (probables con JUnit). */
public final class DistanciaUtils {

    private static final double RADIO_TIERRA_KM = 6371.0;
    /** Velocidad media urbana usada para estimar horas de llegada. */
    public static final double VELOCIDAD_MEDIA_KMH = 25.0;

    private DistanciaUtils() {
    }

    /** Distancia en km (haversine) entre dos coordenadas. */
    public static double kmEntre(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * RADIO_TIERRA_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static double kmEntre(Parada a, Parada b) {
        if (a == null || b == null || !a.tieneCoordenadas() || !b.tieneCoordenadas()) return 0;
        return kmEntre(a.getLatitud(), a.getLongitud(), b.getLatitud(), b.getLongitud());
    }

    /** Suma de los tramos entre paradas consecutivas. */
    public static double distanciaTotalKm(List<Parada> paradas) {
        double total = 0;
        Parada anterior = null;
        for (Parada p : paradas) {
            if (!p.tieneCoordenadas()) continue;
            if (anterior != null) total += kmEntre(anterior, p);
            anterior = p;
        }
        return total;
    }

    /** Minutos de conducción estimados para una distancia. */
    public static int minutosConduccion(double km) {
        return (int) Math.round(km / VELOCIDAD_MEDIA_KMH * 60);
    }

    /**
     * Ordena las paradas pendientes por vecino más cercano respetando {@link Parada.Orden}:
     * completadas (tal cual) → PRIMERA → AUTOMATICO (vecino más cercano) → ULTIMA.
     *
     * Si hay alguna PRIMERA pendiente, las automáticas se ordenan desde ella: es de donde se saldrá.
     *
     * @param origenLat latitud del punto de partida (posición actual) o null
     * @param origenLng longitud del punto de partida o null; si es null se parte de la última completada
     */
    public static List<Parada> ordenarVecinoMasCercano(List<Parada> paradas, Double origenLat, Double origenLng) {
        List<Parada> completadas = new ArrayList<>();
        List<Parada> primeras = new ArrayList<>();
        List<Parada> automaticas = new ArrayList<>();
        List<Parada> ultimas = new ArrayList<>();
        for (Parada p : paradas) {
            if (p.isCompletada()) {
                completadas.add(p);
            } else {
                switch (p.getOrden()) {
                    case PRIMERA:
                        primeras.add(p);
                        break;
                    case ULTIMA:
                        ultimas.add(p);
                        break;
                    default:
                        automaticas.add(p);
                }
            }
        }

        List<Parada> resultado = new ArrayList<>(completadas);
        resultado.addAll(primeras);

        Double lat = origenLat, lng = origenLng;
        for (Parada p : primeras) {
            if (!p.tieneCoordenadas()) continue;
            lat = p.getLatitud();
            lng = p.getLongitud();
        }
        if (lat == null || lng == null) {
            Parada ref = !resultado.isEmpty() ? resultado.get(resultado.size() - 1)
                    : (!automaticas.isEmpty() ? automaticas.get(0) : null);
            if (ref != null && ref.tieneCoordenadas()) {
                lat = ref.getLatitud();
                lng = ref.getLongitud();
            }
        }

        List<Parada> restantes = new ArrayList<>(automaticas);
        while (!restantes.isEmpty()) {
            Parada mejor = restantes.get(0);
            if (lat != null && lng != null) {
                double mejorKm = Double.MAX_VALUE;
                for (Parada p : restantes) {
                    if (!p.tieneCoordenadas()) continue;
                    double km = kmEntre(lat, lng, p.getLatitud(), p.getLongitud());
                    if (km < mejorKm) {
                        mejorKm = km;
                        mejor = p;
                    }
                }
            }
            restantes.remove(mejor);
            resultado.add(mejor);
            if (mejor.tieneCoordenadas()) {
                lat = mejor.getLatitud();
                lng = mejor.getLongitud();
            }
        }
        resultado.addAll(ultimas);
        return resultado;
    }
}
