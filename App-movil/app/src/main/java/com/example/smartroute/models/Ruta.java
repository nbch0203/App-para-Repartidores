package com.example.smartroute.models;

import androidx.annotation.Nullable;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Ruta de reparto de un día: lista ordenada de paradas más metadatos. */
public class Ruta implements Serializable {

    private Long id;
    private String nombre;
    private String descripcion;
    private String ciudad;
    private String punto_inicio;
    private String punto_final;
    private double distancia_total_km;
    private ArrayList<Parada> paradas_de_ruta = new ArrayList<>();
    private long fechaCreacionMillis;
    private boolean iniciada;
    private String horaFinEstimada = "--:--";
    private int minutosEstimados;

    public Ruta() {
    }

    public Ruta(Long id, String nombre, String descripcion, String ciudad,
                String punto_inicio, String punto_final, Date fechacreacion) {
        this.id = id;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.ciudad = ciudad;
        this.punto_inicio = punto_inicio;
        this.punto_final = punto_final;
        this.fechaCreacionMillis = fechacreacion == null ? System.currentTimeMillis() : fechacreacion.getTime();
    }

    // ---- Consultas ----

    public List<Parada> getParadas() {
        if (paradas_de_ruta == null) paradas_de_ruta = new ArrayList<>();
        return paradas_de_ruta;
    }

    @Nullable
    public Parada buscarParada(long paradaId) {
        for (Parada p : getParadas()) {
            if (p.getId() != null && p.getId() == paradaId) return p;
        }
        return null;
    }

    public int indiceDe(long paradaId) {
        List<Parada> ps = getParadas();
        for (int i = 0; i < ps.size(); i++) {
            Long id = ps.get(i).getId();
            if (id != null && id == paradaId) return i;
        }
        return -1;
    }

    public int contar(EstadoParada estado) {
        int n = 0;
        for (Parada p : getParadas()) if (p.getEstado() == estado) n++;
        return n;
    }

    public int getEntregadas() {
        return contar(EstadoParada.ENTREGADO);
    }

    public int getIncidencias() {
        return contar(EstadoParada.INCIDENCIA);
    }

    public int getPendientes() {
        return contar(EstadoParada.PENDIENTE);
    }

    public int getTotal() {
        return getParadas().size();
    }

    @Nullable
    public Parada primeraPendiente() {
        for (Parada p : getParadas()) if (!p.isCompletada()) return p;
        return null;
    }

    public List<Parada> paradasCon(EstadoParada estado) {
        List<Parada> out = new ArrayList<>();
        for (Parada p : getParadas()) if (p.getEstado() == estado) out.add(p);
        return out;
    }

    public long siguienteIdParada() {
        long max = 0;
        for (Parada p : getParadas()) if (p.getId() != null && p.getId() > max) max = p.getId();
        return max + 1;
    }

    /** Copia profunda con otro id y otro nombre (duplicar ruta): clona también cada parada. */
    public Ruta copiarCon(Long nuevoId, String nuevoNombre) {
        Ruta copia = new Ruta(nuevoId, nuevoNombre, descripcion, ciudad, punto_inicio, punto_final,
                new java.util.Date());
        for (Parada p : getParadas()) {
            copia.getParadas().add(p.clonar());
        }
        copia.setDistanciaTotalKm(distancia_total_km);
        return copia;
    }

    // ---- Getters / setters ----

    public Long getId() {
        return id;
    }

    /** Lo usa el repositorio al normalizar rutas antiguas cuyo JSON no traía id. */
    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getCiudad() {
        return ciudad;
    }

    public void setCiudad(String ciudad) {
        this.ciudad = ciudad;
    }

    public String getPunto_inicio() {
        return punto_inicio;
    }

    public void setPunto_inicio(String punto_inicio) {
        this.punto_inicio = punto_inicio;
    }

    public String getPunto_final() {
        return punto_final;
    }

    public void setPunto_final(String punto_final) {
        this.punto_final = punto_final;
    }

    public double getDistanciaTotalKm() {
        return distancia_total_km;
    }

    public void setDistanciaTotalKm(double distanciaTotalKm) {
        this.distancia_total_km = distanciaTotalKm;
    }

    public Date getFechacreacion() {
        return new Date(fechaCreacionMillis);
    }

    public void setFechacreacion(Date fechacreacion) {
        this.fechaCreacionMillis = fechacreacion == null ? 0 : fechacreacion.getTime();
    }

    public boolean isIniciada() {
        return iniciada;
    }

    public void setIniciada(boolean iniciada) {
        this.iniciada = iniciada;
    }

    public String getHoraFinEstimada() {
        return horaFinEstimada == null ? "--:--" : horaFinEstimada;
    }

    public void setHoraFinEstimada(String horaFinEstimada) {
        this.horaFinEstimada = horaFinEstimada;
    }

    /** Minutos totales estimados hasta terminar las paradas pendientes ("5h 53m" del prototipo). */
    public int getMinutosEstimados() {
        return minutosEstimados;
    }

    public void setMinutosEstimados(int minutosEstimados) {
        this.minutosEstimados = minutosEstimados;
    }
}
