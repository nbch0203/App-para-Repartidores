package com.example.smartroute.util;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.smartroute.service.UbicacionLiveData;
import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.Granularity;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/**
 * Lectura única de la posición, para el botón "centrar en mí" cuando la ruta todavía no ha
 * empezado (y por tanto el servicio de seguimiento no está activo).
 */
public final class UbicacionPuntual {

    public interface Callback {
        void onUbicacion(@Nullable Location location);
    }

    private static final long MAX_EDAD_MS = 60000;

    private UbicacionPuntual() {
    }

    public static boolean hayPermiso(Context ctx) {
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Una posición de hace más de un minuto ya no dice dónde está el repartidor. */
    public static boolean esReciente(@Nullable Location l) {
        return l != null && edadMs(l) < MAX_EDAD_MS;
    }

    public static long edadMs(Location l) {
        return (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000L;
    }

    /**
     * Da la posición actual y la publica también en {@link UbicacionLiveData}. Si la publicada es
     * reciente se usa tal cual; null si no hay permiso, señal o ubicación activada.
     */
    @SuppressLint("MissingPermission") // comprobado en hayPermiso()
    public static void pedir(Context ctx, Callback cb) {
        if (!hayPermiso(ctx)) {
            cb.onUbicacion(null);
            return;
        }
        Location publicada = UbicacionLiveData.get().getValue();
        if (esReciente(publicada)) {
            cb.onUbicacion(publicada);
            return;
        }
        FusedLocationProviderClient cliente = LocationServices.getFusedLocationProviderClient(ctx.getApplicationContext());
        CurrentLocationRequest req = new CurrentLocationRequest.Builder()
                // El modo de bajo consumo puede no encender el GPS, y sin posición la ruta no se ordena desde aquí
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
                .setDurationMillis(10000)
                .setMaxUpdateAgeMillis(MAX_EDAD_MS)
                .build();
        try {
            cliente.getCurrentLocation(req, null)
                    .addOnSuccessListener(loc -> {
                        if (loc != null) UbicacionLiveData.get().setValue(loc);
                        cb.onUbicacion(loc);
                    })
                    .addOnFailureListener(e -> ultimaConocida(cliente, cb));
        } catch (SecurityException e) {
            cb.onUbicacion(null);
        }
    }

    @SuppressLint("MissingPermission")
    private static void ultimaConocida(FusedLocationProviderClient cliente, Callback cb) {
        try {
            cliente.getLastLocation()
                    .addOnSuccessListener(loc -> {
                        if (loc != null) UbicacionLiveData.get().setValue(loc);
                        cb.onUbicacion(loc);
                    })
                    .addOnFailureListener(e -> cb.onUbicacion(null));
        } catch (SecurityException e) {
            cb.onUbicacion(null);
        }
    }
}
