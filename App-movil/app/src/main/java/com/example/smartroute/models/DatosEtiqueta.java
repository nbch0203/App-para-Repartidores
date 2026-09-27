package com.example.smartroute.models;

import androidx.annotation.Nullable;

import java.io.Serializable;

/** Datos extraídos de una etiqueta de paquetería (código de barras/QR + texto impreso). */
public class DatosEtiqueta implements Serializable {

    @Nullable
    public String destinatario;
    @Nullable
    public String direccion;   // "Calle Mayor 12, 3ºA"
    @Nullable
    public String zona;        // "28013 Madrid"
    @Nullable
    public String telefono;
    @Nullable
    public String codigo;      // nº de envío / tracking (del código de barras o del texto)

    /** Hay lo mínimo para crear una parada. */
    public boolean esUtil() {
        return noVacio(direccion) || noVacio(codigo);
    }

    /** Se ha leído la dirección, que es lo que permite geocodificar la parada. */
    public boolean tieneDireccion() {
        return noVacio(direccion);
    }

    /** Dirección completa para buscar en el geocodificador. */
    public String consultaGeocoder() {
        StringBuilder sb = new StringBuilder();
        if (noVacio(direccion)) sb.append(direccion);
        if (noVacio(zona)) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(zona);
        }
        return sb.toString();
    }

    /**
     * Combina con otra lectura de la misma etiqueta. En los textos (dirección, zona, destinatario)
     * gana el más completo: el OCR puede leer primero media línea y luego la línea entera.
     * El teléfono y el nº de envío se conservan en cuanto se leen una vez.
     */
    public void completarCon(DatosEtiqueta otro) {
        if (otro == null) return;
        destinatario = masCompleto(destinatario, otro.destinatario);
        direccion = masCompleto(direccion, otro.direccion);
        zona = masCompleto(zona, otro.zona);
        if (!noVacio(telefono)) telefono = otro.telefono;
        if (!noVacio(codigo)) codigo = otro.codigo;
    }

    /** Se queda con el texto que aporta más información (y evita perder uno por otro vacío). */
    @Nullable
    private static String masCompleto(@Nullable String actual, @Nullable String nuevo) {
        if (!noVacio(nuevo)) return actual;
        if (!noVacio(actual)) return nuevo;
        return nuevo.trim().length() > actual.trim().length() ? nuevo : actual;
    }

    public static boolean noVacio(@Nullable String s) {
        return s != null && !s.trim().isEmpty();
    }
}
