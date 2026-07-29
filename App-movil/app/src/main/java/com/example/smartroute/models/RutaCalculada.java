package com.example.smartroute.models;

import androidx.annotation.Nullable;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * Trayecto por carretera devuelto por el enrutador (OSRM): geometría, distancia/duración y,
 * por cada tramo entre paradas, los pasos con las maniobras. Sin dependencias de Android.
 */
public class RutaCalculada implements Serializable {

    /** Una maniobra ("gira a la derecha en Calle X"). */
    public static class Paso implements Serializable {
        public final String tipo;        // depart, turn, new name, continue, arrive, roundabout, …
        @Nullable
        public final String modificador; // left, right, slight left, straight, uturn, …
        public final String calle;
        public final int salida;         // salida de rotonda (0 si no aplica)
        public final double distanciaM;  // longitud del paso hasta la siguiente maniobra
        public final double duracionS;
        public final double lat, lon;    // dónde se hace la maniobra
        public final int indicePunto;    // índice en la geometría donde empieza el paso

        public Paso(String tipo, @Nullable String modificador, String calle, int salida, double distanciaM,
                    double duracionS, double lat, double lon, int indicePunto) {
            this.tipo = tipo;
            this.modificador = modificador;
            this.calle = calle;
            this.salida = salida;
            this.distanciaM = distanciaM;
            this.duracionS = duracionS;
            this.lat = lat;
            this.lon = lon;
            this.indicePunto = indicePunto;
        }

        public boolean esLlegada() {
            return "arrive".equals(tipo);
        }
    }

    /** Tramo entre dos waypoints consecutivos (origen→parada o parada→parada). */
    public static class Tramo implements Serializable {
        public final double distanciaM;
        public final double duracionS;
        public final int indiceInicio;
        public final int indiceFin;
        public final List<Paso> pasos;

        public Tramo(double distanciaM, double duracionS, int indiceInicio, int indiceFin, List<Paso> pasos) {
            this.distanciaM = distanciaM;
            this.duracionS = duracionS;
            this.indiceInicio = indiceInicio;
            this.indiceFin = indiceFin;
            this.pasos = pasos;
        }
    }

    public final double[] lats;
    public final double[] lons;
    /** Distancia acumulada (m) desde el inicio hasta cada punto de la geometría. */
    public final double[] acumM;
    public final double distanciaM;
    public final double duracionS;
    public final List<Tramo> tramos;
    /** true si el primer waypoint es la posición del repartidor (los tramos empiezan en el origen). */
    public final boolean desdeOrigen;
    /** Identifica el conjunto de paradas con el que se calculó (para no repetir peticiones). */
    public final String firma;
    public final long creadaMillis = System.currentTimeMillis();

    public RutaCalculada(double[] lats, double[] lons, double[] acumM, double distanciaM, double duracionS,
                         List<Tramo> tramos, boolean desdeOrigen, String firma) {
        this.lats = lats;
        this.lons = lons;
        this.acumM = acumM;
        this.distanciaM = distanciaM;
        this.duracionS = duracionS;
        this.tramos = tramos == null ? Collections.emptyList() : tramos;
        this.desdeOrigen = desdeOrigen;
        this.firma = firma;
    }

    public int numPuntos() {
        return lats.length;
    }

    /** Distancia por la ruta (m) entre dos índices de la geometría. */
    public double distanciaEntre(int desde, int hasta) {
        if (desde < 0 || hasta < 0 || desde >= acumM.length || hasta >= acumM.length) return 0;
        return Math.max(0, acumM[hasta] - acumM[desde]);
    }
}
