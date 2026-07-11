package com.example.smartroute.models;

import java.io.Serializable;

/** Metadatos ligeros de una ruta para pintarla en la lista sin cargar todas sus paradas. */
public class FichaRuta implements Serializable {

    private Long id;
    private String nombre;
    private String ciudad;
    private int numParadas;
    private int entregadas;
    private double km;
    private long fechaCreacionMillis;
    private long millisUltimaApertura;
    private boolean iniciada;

    public FichaRuta() {
    }

    /** Extrae la ficha de una ruta completa. */
    public static FichaRuta de(Ruta r) {
        FichaRuta f = new FichaRuta();
        f.id = r.getId();
        f.nombre = r.getNombre();
        f.ciudad = r.getCiudad();
        f.numParadas = r.getTotal();
        f.entregadas = r.getEntregadas();
        f.km = r.getDistanciaTotalKm();
        f.fechaCreacionMillis = r.getFechacreacion() == null ? 0 : r.getFechacreacion().getTime();
        f.iniciada = r.isIniciada();
        return f;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getCiudad() {
        return ciudad;
    }

    public void setCiudad(String ciudad) {
        this.ciudad = ciudad;
    }

    public int getNumParadas() {
        return numParadas;
    }

    public void setNumParadas(int numParadas) {
        this.numParadas = numParadas;
    }

    public int getEntregadas() {
        return entregadas;
    }

    public void setEntregadas(int entregadas) {
        this.entregadas = entregadas;
    }

    public double getKm() {
        return km;
    }

    public void setKm(double km) {
        this.km = km;
    }

    public long getFechaCreacionMillis() {
        return fechaCreacionMillis;
    }

    public void setFechaCreacionMillis(long fechaCreacionMillis) {
        this.fechaCreacionMillis = fechaCreacionMillis;
    }

    public long getMillisUltimaApertura() {
        return millisUltimaApertura;
    }

    public void setMillisUltimaApertura(long millisUltimaApertura) {
        this.millisUltimaApertura = millisUltimaApertura;
    }

    public boolean isIniciada() {
        return iniciada;
    }

    public void setIniciada(boolean iniciada) {
        this.iniciada = iniciada;
    }
}
