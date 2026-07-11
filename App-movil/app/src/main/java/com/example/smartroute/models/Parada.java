package com.example.smartroute.models;

import androidx.annotation.Nullable;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Parada de la ruta. Equivale a la interfaz {@code Stop} del prototipo más los campos que
 * se editan en la pantalla "Edita la parada".
 */
public class Parada implements Serializable {

    /** Posición forzada de la parada dentro de la ruta. */
    public enum Orden { PRIMERA, AUTOMATICO, ULTIMA }

    /** Tipo de servicio en la parada. */
    public enum Tipo { ENTREGA, RECOGIDA }

    private Long id;
    private String codigo;          // "PKG-001"
    private String destinatario;    // "Carlos Ruiz"
    private String direccion;       // "Calle Mayor 12, 3ºA"
    private String zona;            // "Centro, 28013"
    private Double latitud;
    private Double longitud;
    private String horaEstimada;    // "09:00"
    private EstadoParada estado = EstadoParada.PENDIENTE;
    @Nullable
    private TipoIncidencia incidencia;

    // Campos de "Edita la parada"
    private int numPaquetes = 1;
    private Orden orden = Orden.AUTOMATICO;
    private Tipo tipo = Tipo.ENTREGA;
    private String telefono;
    private String codigoPuerta;
    private String nota;
    private int tiempoEnParadaMin = 5;
    private List<String> localizadores = new ArrayList<>();
    private long fechaEstadoMillis;

    public Parada() {
    }

    public Parada(Long id, String codigo, String destinatario, String direccion, String zona,
                  Double latitud, Double longitud, String horaEstimada) {
        this.id = id;
        this.codigo = codigo;
        this.destinatario = destinatario;
        this.direccion = direccion;
        this.zona = zona;
        this.latitud = latitud;
        this.longitud = longitud;
        this.horaEstimada = horaEstimada;
    }

    /**
     * Alta a partir de una etiqueta escaneada. El nº de envío leído del código de barras pasa a ser
     * la referencia de la parada; si no hay, se usa la referencia correlativa indicada.
     */
    public static Parada desdeEtiqueta(long id, @Nullable String codigoLeido, @Nullable String refPorDefecto,
                                       @Nullable String destinatario, @Nullable String direccion,
                                       @Nullable String zona, @Nullable String telefono,
                                       @Nullable Double lat, @Nullable Double lon) {
        String ref = codigoLeido != null && !codigoLeido.trim().isEmpty() ? codigoLeido.trim() : refPorDefecto;
        Parada p = new Parada(id, ref, destinatario, direccion, zona, lat, lon, "--:--");
        p.setTelefono(telefono);
        return p;
    }

    /** Copia con nuevo id (para "Duplicar parada"). */
    public Parada copiar(Long nuevoId, String nuevoCodigo) {
        Parada p = new Parada(nuevoId, nuevoCodigo, destinatario, direccion, zona, latitud, longitud, horaEstimada);
        p.numPaquetes = numPaquetes;
        p.orden = orden;
        p.tipo = tipo;
        p.telefono = telefono;
        p.codigoPuerta = codigoPuerta;
        p.nota = nota;
        p.tiempoEnParadaMin = tiempoEnParadaMin;
        p.localizadores = new ArrayList<>(localizadores);
        return p;
    }

    /** Copia completa (mismo id y estado) para editar sin tocar el original hasta guardar. */
    public Parada clonar() {
        Parada p = copiar(id, codigo);
        p.estado = estado;
        p.incidencia = incidencia;
        p.fechaEstadoMillis = fechaEstadoMillis;
        return p;
    }

    // ---- Estado ----

    public boolean isCompletada() {
        return getEstado() != EstadoParada.PENDIENTE;
    }

    public boolean tieneCoordenadas() {
        return latitud != null && longitud != null;
    }

    public void marcarEntregado() {
        estado = EstadoParada.ENTREGADO;
        incidencia = null;
        fechaEstadoMillis = System.currentTimeMillis();
    }

    public void marcarIncidencia(TipoIncidencia tipoIncidencia) {
        estado = EstadoParada.INCIDENCIA;
        incidencia = tipoIncidencia;
        fechaEstadoMillis = System.currentTimeMillis();
    }

    public void reiniciar() {
        estado = EstadoParada.PENDIENTE;
        incidencia = null;
        fechaEstadoMillis = 0;
    }

    // ---- Getters / setters ----

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public String getDestinatario() {
        return destinatario;
    }

    public void setDestinatario(String destinatario) {
        this.destinatario = destinatario;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public String getZona() {
        return zona;
    }

    public void setZona(String zona) {
        this.zona = zona;
    }

    public Double getLatitud() {
        return latitud;
    }

    public void setLatitud(Double latitud) {
        this.latitud = latitud;
    }

    public Double getLongitud() {
        return longitud;
    }

    public void setLongitud(Double longitud) {
        this.longitud = longitud;
    }

    public String getHoraEstimada() {
        return horaEstimada;
    }

    public void setHoraEstimada(String horaEstimada) {
        this.horaEstimada = horaEstimada;
    }

    public EstadoParada getEstado() {
        return estado == null ? EstadoParada.PENDIENTE : estado;
    }

    public void setEstado(EstadoParada estado) {
        this.estado = estado;
    }

    @Nullable
    public TipoIncidencia getIncidencia() {
        return incidencia;
    }

    public int getNumPaquetes() {
        return numPaquetes;
    }

    public void setNumPaquetes(int numPaquetes) {
        this.numPaquetes = Math.max(1, numPaquetes);
    }

    public Orden getOrden() {
        return orden == null ? Orden.AUTOMATICO : orden;
    }

    public void setOrden(Orden orden) {
        this.orden = orden;
    }

    public Tipo getTipo() {
        return tipo == null ? Tipo.ENTREGA : tipo;
    }

    public void setTipo(Tipo tipo) {
        this.tipo = tipo;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getCodigoPuerta() {
        return codigoPuerta;
    }

    public void setCodigoPuerta(String codigoPuerta) {
        this.codigoPuerta = codigoPuerta;
    }

    public String getNota() {
        return nota;
    }

    public void setNota(String nota) {
        this.nota = nota;
    }

    public int getTiempoEnParadaMin() {
        return tiempoEnParadaMin;
    }

    public void setTiempoEnParadaMin(int tiempoEnParadaMin) {
        this.tiempoEnParadaMin = tiempoEnParadaMin;
    }

    public List<String> getLocalizadores() {
        if (localizadores == null) localizadores = new ArrayList<>();
        return localizadores;
    }

    public void setLocalizadores(List<String> localizadores) {
        this.localizadores = localizadores;
    }

    public long getFechaEstadoMillis() {
        return fechaEstadoMillis;
    }
}
