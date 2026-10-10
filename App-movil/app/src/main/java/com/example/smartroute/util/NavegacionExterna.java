package com.example.smartroute.util;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.example.smartroute.R;
import com.example.smartroute.SmartRouteApp;
import com.example.smartroute.models.Parada;

/** Abre una parada en la app elegida en el perfil: Google Maps o Waze. */
public final class NavegacionExterna {

    private NavegacionExterna() {
    }

    private static boolean conWaze(Context ctx) {
        return ((SmartRouteApp) ctx.getApplicationContext()).getPreferencias().isWaze();
    }

    /** Nombre de la app elegida, para los botones que la abren. */
    public static int nombreApp(Context ctx) {
        return conWaze(ctx) ? R.string.waze : R.string.open_in_google_maps;
    }

    public static void abrir(Context ctx, Parada p) {
        if (p == null) return;
        String destino = p.getDireccion() + (p.getZona() == null || p.getZona().isEmpty() ? "" : ", " + p.getZona());
        if (conWaze(ctx)) {
            String lugar = p.tieneCoordenadas() ? "ll=" + p.getLatitud() + "," + p.getLongitud() : "q=" + Uri.encode(destino);
            try {
                ctx.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://waze.com/ul?" + lugar + "&navigate=yes")).setPackage("com.waze"));
                return;
            } catch (ActivityNotFoundException e) {
                Toast.makeText(ctx, R.string.waze_not_installed, Toast.LENGTH_LONG).show();
            }
        }
        Intent principal;
        if (p.tieneCoordenadas()) {
            // Navegación turn-by-turn de Google Maps hacia las coordenadas exactas
            principal = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("google.navigation:q=" + p.getLatitud() + "," + p.getLongitud() + "&mode=d"));
        } else {
            principal = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(destino)));
        }
        principal.setPackage("com.google.android.apps.maps"); // con varias apps de mapas, que no pregunte cada vez
        try {
            ctx.startActivity(principal);
        } catch (ActivityNotFoundException e) {
            // Sin Google Maps: intento genérico geo: que abre cualquier app de mapas
            try {
                ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(destino))));
            } catch (ActivityNotFoundException e2) {
                Toast.makeText(ctx, R.string.no_navigation_app, Toast.LENGTH_SHORT).show();
            }
        }
    }
}
