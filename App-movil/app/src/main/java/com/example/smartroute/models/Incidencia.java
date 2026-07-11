package com.example.smartroute.models;

import java.io.Serializable;

/** Registro de una incidencia asociada a una parada. */
public class Incidencia implements Serializable {

    private Long id;
    private TipoIncidencia tipo;
    private String descripcion;
    private Long paradaID;
    private long fechaMillis;

    public Incidencia() {
        // Constructor vacío para la deserialización
    }

    public Incidencia(Long id, TipoIncidencia tipo, String descripcion, Long paradaID) {
        this.id = id;
        this.tipo = tipo;
        this.descripcion = descripcion;
        this.paradaID = paradaID;
        this.fechaMillis = System.currentTimeMillis();
    }

    public Long getId() {
        return id;
    }

    public TipoIncidencia getTipo() {
        return tipo;
    }

    public void setTipo(TipoIncidencia tipo) {
        this.tipo = tipo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public Long getParadaID() {
        return paradaID;
    }

    public void setParadaID(Long paradaID) {
        this.paradaID = paradaID;
    }

    public long getFechaMillis() {
        return fechaMillis;
    }
}
