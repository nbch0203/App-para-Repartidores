package com.example.smartroute.util;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.smartroute.R;
import com.example.smartroute.models.Parada;

/** Acciones de contacto con el destinatario: llamar, WhatsApp y copiar la dirección. */
public final class Contacto {

    private Contacto() {
    }

    public static boolean tieneTelefono(Parada p) {
        return p != null && !TextUtils.isEmpty(p.getTelefono());
    }

    /** Abre el marcador con el número ya puesto (no llama solo: no hace falta permiso CALL_PHONE). */
    public static void llamar(Context ctx, Parada p) {
        if (!tieneTelefono(p)) return;
        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + p.getTelefono().replaceAll("\\s+", "")));
        try {
            ctx.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, R.string.no_phone_app, Toast.LENGTH_SHORT).show();
        }
    }

    /** Abre WhatsApp con un mensaje de aviso al destinatario. */
    public static void whatsapp(Context ctx, Parada p) {
        if (!tieneTelefono(p)) return;
        String numero = numeroWhatsapp(p.getTelefono());
        String nombre = p.getDestinatario() == null ? "" : p.getDestinatario().split("\\s+")[0];
        String texto = ctx.getString(R.string.whatsapp_message, nombre).trim();
        Intent i = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/" + numero + "?text=" + Uri.encode(texto)));
        try {
            ctx.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, R.string.no_whatsapp, Toast.LENGTH_SHORT).show();
        }
    }

    /** wa.me exige el prefijo del país y sin "+": "611 22 33 44" → "34611223344". */
    static String numeroWhatsapp(String telefono) {
        return EtiquetaParser.normalizarTelefono(telefono).replace("+", "");
    }

    /** Copia la dirección completa al portapapeles (para pegarla en otra app). */
    public static void copiarDireccion(Context ctx, Parada p) {
        if (p == null) return;
        copiarTexto(ctx, p.getCodigo(), p.getDireccion() + (TextUtils.isEmpty(p.getZona()) ? "" : ", " + p.getZona()));
    }

    /** Copia un texto suelto (p. ej. el nº de paquete) al portapapeles. */
    public static void copiarTexto(Context ctx, @Nullable String etiqueta, @Nullable String texto) {
        if (TextUtils.isEmpty(texto)) return;
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText(etiqueta, texto));
        Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show();
    }
}
