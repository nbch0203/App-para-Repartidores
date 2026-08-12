package com.example.smartroute.service;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import com.example.smartroute.MainActivity;
import com.example.smartroute.R;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/**
 * Seguimiento GPS mientras la ruta está en curso. Servicio en primer plano (obligatorio desde
 * Android 8 para recibir ubicación en segundo plano) que publica cada posición en {@link UbicacionLiveData}.
 */
public class GpsTrackingService extends Service {

    private static final String TAG = "GpsTrackingService";
    private static final String CANAL_ID = "seguimiento_ruta";
    private static final int NOTIFICACION_ID = 1001;

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location location = locationResult.getLastLocation();
                if (location == null || Simulador.activo()) return;
                Log.d(TAG, "Ubicación: " + location.getLatitude() + ", " + location.getLongitude()
                        + " (±" + location.getAccuracy() + " m)");
                UbicacionLiveData.get().postValue(location);
            }
        };
    }

    @SuppressLint("MissingPermission") // comprobado en tienePermiso()
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // startForeground() debe llamarse en los 5 s siguientes a startForegroundService()
        crearCanal();
        int tipo = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0;
        try {
            ServiceCompat.startForeground(this, NOTIFICACION_ID, crearNotificacion(), tipo);
        } catch (RuntimeException e) {
            // Android 12+/14+ lo prohíbe en segundo plano o sin permiso: mejor sin GPS que cerrar la app
            Log.e(TAG, "No se puede pasar a primer plano", e);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!tienePermiso()) {
            Log.w(TAG, "Sin permiso de ubicación; el servicio se detiene");
            stopSelf();
            return START_NOT_STICKY;
        }
        // Sin distancia mínima: parado también llegan lecturas, y su ausencia significa que no hay señal
        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000)
                .setMinUpdateIntervalMillis(1500)
                .build();
        try {
            fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
        } catch (SecurityException e) {
            Log.e(TAG, "Permiso revocado", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        // Reiniciado por el sistema no tendría acceso a la ubicación: lo relanza RutaFragment al volver
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        Simulador.parar();
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    private boolean tienePermiso() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void crearCanal() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CANAL_ID) != null) return;
        NotificationChannel canal = new NotificationChannel(CANAL_ID, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW);
        canal.setDescription(getString(R.string.notif_channel_desc));
        nm.createNotificationChannel(canal);
    }

    private Notification crearNotificacion() {
        Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CANAL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setContentIntent(pi)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .build();
    }
}
