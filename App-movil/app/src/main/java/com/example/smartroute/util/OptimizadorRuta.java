package com.example.smartroute.util;

import androidx.annotation.Nullable;

import com.example.smartroute.models.Parada;

import java.util.ArrayList;
import java.util.List;

/**
 * Aplica a la ruta el orden de visita que devuelve OSRM. Sin dependencias de Android para poder
 * probarlo con JUnit, porque aquí un fallo silencioso haría perder paradas.
 */
public final class OptimizadorRuta {

    private OptimizadorRuta() {
    }

    /**
     * Paradas que se envían a optimizar: las pendientes con coordenadas y orden automático.
     * Las completadas no se tocan, y PRIMERA/ÚLTIMA las coloca el repartidor a mano.
     */
    public static List<Parada> candidatas(List<Parada> paradas) {
        List<Parada> out = new ArrayList<>();
        for (Parada p : paradas) {
            if (p.isCompletada()) continue;
            if (!p.tieneCoordenadas()) continue;
            if (p.getOrden() != Parada.Orden.AUTOMATICO) continue;
            out.add(p);
        }
        return out;
    }

    /**
     * Las paradas que se pidió optimizar tal y como están AHORA en la ruta: mientras respondía la red
     * pueden haberse editado (el repositorio cambia el objeto) y hay que conservar esos cambios.
     *
     * @return en el orden de {@code pedidas}; null si las candidatas ya no son las mismas
     */
    @Nullable
    public static List<Parada> resolver(List<Parada> paradas, List<Parada> pedidas) {
        List<Parada> ahora = candidatas(paradas);
        if (ahora.size() != pedidas.size()) return null;
        List<Parada> out = new ArrayList<>(pedidas.size());
        for (Parada pedida : pedidas) {
            for (Parada p : ahora) {
                if (p.getId() != null && p.getId().equals(pedida.getId())) {
                    out.add(p);
                    break;
                }
            }
        }
        return out.size() == pedidas.size() ? out : null;
    }

    /**
     * Punto {lat, lon} desde el que se ordenan las automáticas: la última PRIMERA pendiente (se visitan
     * antes), si no la posición del repartidor y, sin GPS, la parada que se marcó más tarde.
     */
    @Nullable
    public static double[] ancla(List<Parada> paradas, @Nullable double[] origen) {
        double[] primera = null;
        double[] hecha = null;
        long cuando = Long.MIN_VALUE;
        for (Parada p : paradas) {
            if (!p.tieneCoordenadas()) continue;
            double[] punto = {p.getLatitud(), p.getLongitud()};
            if (p.isCompletada()) {
                if (p.getFechaEstadoMillis() >= cuando) {
                    cuando = p.getFechaEstadoMillis();
                    hecha = punto;
                }
            } else if (p.getOrden() == Parada.Orden.PRIMERA) {
                primera = punto;
            }
        }
        return primera != null ? primera : origen != null ? origen : hecha;
    }

    /** Donde acaban las automáticas: la primera ÚLTIMA pendiente con coordenadas, o null si no hay. */
    @Nullable
    public static Parada meta(List<Parada> paradas) {
        for (Parada p : paradas) {
            if (!p.isCompletada() && p.tieneCoordenadas() && p.getOrden() == Parada.Orden.ULTIMA) return p;
        }
        return null;
    }

    /**
     * Reconstruye la lista completa con el orden devuelto por OSRM:
     * completadas (intactas) → PRIMERA → automáticas reordenadas → sin coordenadas → ÚLTIMA.
     *
     * @param waypointIndex posición de visita de cada waypoint enviado, sin contar la meta
     * @param conOrigen     true si el primer waypoint era la posición del repartidor
     * @return null si el orden recibido es incoherente (índice repetido o fuera de rango); el
     * llamante debe entonces quedarse con el orden que ya tenía o usar el de línea recta.
     */
    @Nullable
    public static List<Parada> aplicarOrden(List<Parada> paradas, List<Parada> candidatas,
                                            int[] waypointIndex, boolean conOrigen) {
        if (paradas == null || candidatas == null || waypointIndex == null) return null;
        int desplazamiento = conOrigen ? 1 : 0;
        if (waypointIndex.length != candidatas.size() + desplazamiento) return null;

        // Colocar cada candidata en el hueco que le asigna OSRM
        Parada[] ordenadas = new Parada[candidatas.size()];
        for (int i = 0; i < candidatas.size(); i++) {
            int pos = waypointIndex[i + desplazamiento] - desplazamiento;
            if (pos < 0 || pos >= ordenadas.length) return null;   // índice fuera de rango
            if (ordenadas[pos] != null) return null;               // dos paradas en el mismo hueco
            ordenadas[pos] = candidatas.get(i);
        }
        for (Parada p : ordenadas) {
            if (p == null) return null;                            // hueco sin asignar
        }

        List<Parada> completadas = new ArrayList<>();
        List<Parada> primeras = new ArrayList<>();
        List<Parada> sinCoordenadas = new ArrayList<>();
        List<Parada> ultimas = new ArrayList<>();
        for (Parada p : paradas) {
            if (p.isCompletada()) {
                completadas.add(p);
            } else if (p.getOrden() == Parada.Orden.PRIMERA) {
                primeras.add(p);
            } else if (p.getOrden() == Parada.Orden.ULTIMA) {
                ultimas.add(p);
            } else if (!p.tieneCoordenadas()) {
                sinCoordenadas.add(p);
            }
        }

        List<Parada> resultado = new ArrayList<>(paradas.size());
        resultado.addAll(completadas);
        resultado.addAll(primeras);
        for (Parada p : ordenadas) resultado.add(p);
        resultado.addAll(sinCoordenadas);
        resultado.addAll(ultimas);

        // Invariante: no se pierde ni se duplica ninguna parada
        if (resultado.size() != paradas.size()) return null;
        return resultado;
    }

    /**
     * Sustituye en la ruta el bloque de candidatas por el mismo conjunto ya ordenado, dejando el
     * resto de bloques donde estaban.
     *
     * @return null si {@code ordenadas} no contiene exactamente las mismas paradas que las candidatas
     */
    @Nullable
    public static List<Parada> aplicarListaOrdenada(List<Parada> paradas, List<Parada> candidatas,
                                                    List<Parada> ordenadas) {
        if (paradas == null || candidatas == null || ordenadas == null) return null;
        if (ordenadas.size() != candidatas.size()) return null;
        int[] identidad = new int[candidatas.size()];
        for (int i = 0; i < ordenadas.size(); i++) {
            int pos = indiceDe(candidatas, ordenadas.get(i));
            if (pos < 0) return null;
            identidad[pos] = i;
        }
        return aplicarOrden(paradas, candidatas, identidad, false);
    }

    /** Índice por identidad de objeto (las paradas no implementan equals). */
    private static int indiceDe(List<Parada> lista, Parada p) {
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i) == p) return i;
        }
        return -1;
    }
}
