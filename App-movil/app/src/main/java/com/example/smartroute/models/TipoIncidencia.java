package com.example.smartroute.models;

import androidx.annotation.StringRes;

import com.example.smartroute.R;

/** Motivos de "No entregado" (equivale a IncidentType del prototipo). */
public enum TipoIncidencia {
    AUSENTE(R.string.incident_absent, R.string.incident_absent_short),
    DIRECCION_INCORRECTA(R.string.incident_wrong_address, R.string.incident_wrong_address_short),
    PAQUETE_DANADO(R.string.incident_damaged, R.string.incident_damaged_short),
    RECHAZO_CLIENTE(R.string.incident_rejected, R.string.incident_rejected_short),
    ACCESO_DENEGADO(R.string.incident_no_access, R.string.incident_no_access_short),
    OTRO(R.string.incident_other, R.string.incident_other);

    @StringRes
    private final int etiqueta;
    @StringRes
    private final int etiquetaCorta;

    TipoIncidencia(@StringRes int etiqueta, @StringRes int etiquetaCorta) {
        this.etiqueta = etiqueta;
        this.etiquetaCorta = etiquetaCorta;
    }

    @StringRes
    public int getEtiqueta() {
        return etiqueta;
    }

    /** Versión corta para los botones rápidos del popup de entrega. */
    @StringRes
    public int getEtiquetaCorta() {
        return etiquetaCorta;
    }
}
