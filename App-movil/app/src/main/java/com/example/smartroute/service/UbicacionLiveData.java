package com.example.smartroute.service;

import android.location.Location;

import androidx.lifecycle.MutableLiveData;

/** Última posición conocida publicada por {@link GpsTrackingService}; observable desde cualquier pantalla. */
public final class UbicacionLiveData {

    private static final MutableLiveData<Location> INSTANCIA = new MutableLiveData<>();

    private UbicacionLiveData() {
    }

    public static MutableLiveData<Location> get() {
        return INSTANCIA;
    }
}
