package com.example.smartroute.models;

import java.io.Serializable;

/** Resumen de una jornada de reparto, para las estadísticas y la gráfica semanal. */
public class DiaHistorico implements Serializable {

    /** Fecha en formato yyyy-MM-dd (clave del día). */
    private String fecha;
    private int entregas;
    private int incidencias;
    private double km;
    /** Ruta a la que pertenecen estas cifras; 0 en los registros antiguos. */
    private long rutaId;

    public DiaHistorico() {
    }

    public DiaHistorico(String fecha, int entregas, int incidencias, double km) {
        this.fecha = fecha;
        this.entregas = entregas;
        this.incidencias = incidencias;
        this.km = km;
    }

    public String getFecha() {
        return fecha;
    }

    public void setFecha(String fecha) {
        this.fecha = fecha;
    }

    public int getEntregas() {
        return entregas;
    }

    public void setEntregas(int entregas) {
        this.entregas = entregas;
    }

    public int getIncidencias() {
        return incidencias;
    }

    public void setIncidencias(int incidencias) {
        this.incidencias = incidencias;
    }

    public double getKm() {
        return km;
    }

    public long getRutaId() {
        return rutaId;
    }

    public void setRutaId(long rutaId) {
        this.rutaId = rutaId;
    }

    public void setKm(double km) {
        this.km = km;
    }
}
