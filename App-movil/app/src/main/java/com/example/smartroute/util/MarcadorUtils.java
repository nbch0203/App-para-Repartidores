package com.example.smartroute.util;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.smartroute.R;
import com.example.smartroute.models.EstadoParada;

/** Pines del mapa dibujados con Canvas: cuadrado redondeado numerado como en el prototipo. */
public final class MarcadorUtils {

    private MarcadorUtils() {
    }

    /** Color de la paleta STOP_COLORS para la parada en la posición {@code indice}. */
    public static int colorParada(Context ctx, int indice) {
        TypedArray ta = ctx.getResources().obtainTypedArray(R.array.stop_colors);
        try {
            return ta.getColor(Math.floorMod(indice, ta.length()), Color.BLACK);
        } finally {
            ta.recycle();
        }
    }

    /** Nombre del color ("Azul", "Verde", …) para la cabecera de "Edita la parada". */
    public static String nombreColor(Context ctx, int indice) {
        String[] nombres = ctx.getResources().getStringArray(R.array.stop_color_names);
        return nombres[Math.floorMod(indice, nombres.length)];
    }

    /** Punto azul con halo para la posición del repartidor. */
    public static Bitmap bitmapMiPosicion(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int size = Math.round(36 * d);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int primary = ContextCompat.getColor(ctx, R.color.primary);
        p.setColor(primary);
        p.setAlpha(0x33);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setAlpha(0xFF);
        p.setColor(Color.WHITE);
        c.drawCircle(size / 2f, size / 2f, 8 * d, p);
        p.setColor(primary);
        c.drawCircle(size / 2f, size / 2f, 6 * d, p);
        return bmp;
    }

    /**
     * Pin 26dp: blanco con borde del color de la parada y su número; verde con ✓ si está entregada;
     * rojo con ! si tiene incidencia; la primera pendiente lleva un halo azul.
     */
    public static Bitmap bitmapPin(Context ctx, int indice, EstadoParada estado, boolean esActual) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int lado = Math.round(26 * d);
        int halo = esActual ? Math.round(14 * d) : Math.round(4 * d);
        int size = lado + 2 * halo;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int color = colorParada(ctx, indice);
        int primary = ContextCompat.getColor(ctx, R.color.primary);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (esActual) {
            p.setColor(primary);
            p.setAlpha(0x1F);
            c.drawCircle(size / 2f, size / 2f, size / 2f, p);
            p.setAlpha(0xFF);
        }

        // Sombra
        RectF r = new RectF(halo, halo + 2 * d, halo + lado, halo + lado + 2 * d);
        p.setColor(Color.argb(46, 0, 0, 0));
        c.drawRoundRect(r, 6 * d, 6 * d, p);

        // Cuerpo
        r.set(halo, halo, halo + lado, halo + lado);
        boolean hecha = estado != EstadoParada.PENDIENTE;
        int relleno = estado == EstadoParada.ENTREGADO ? ContextCompat.getColor(ctx, R.color.success)
                : estado == EstadoParada.INCIDENCIA ? ContextCompat.getColor(ctx, R.color.error)
                : Color.WHITE;
        p.setStyle(Paint.Style.FILL);
        p.setColor(relleno);
        c.drawRoundRect(r, 6 * d, 6 * d, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f * d);
        p.setColor(hecha ? Color.WHITE : color);
        RectF borde = new RectF(r);
        borde.inset(1.25f * d, 1.25f * d);
        c.drawRoundRect(borde, 5 * d, 5 * d, p);

        float cx = r.centerX(), cy = r.centerY();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(Color.WHITE);
        p.setStrokeWidth(2.2f * d);
        if (estado == EstadoParada.ENTREGADO) {
            Path check = new Path();
            check.moveTo(cx - 5 * d, cy);
            check.lineTo(cx - 1.5f * d, cy + 3.5f * d);
            check.lineTo(cx + 5.5f * d, cy - 4 * d);
            c.drawPath(check, p);
        } else if (estado == EstadoParada.INCIDENCIA) {
            c.drawLine(cx, cy - 5 * d, cx, cy + 1.5f * d, p);
            c.drawCircle(cx, cy + 5 * d, 1.3f * d, fill(p));
        } else {
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(0xFF1C1B1F); // oscuro sobre el pin blanco: la paleta no llega a 4.5:1
            t.setTextAlign(Paint.Align.CENTER);
            t.setTextSize(11 * d);
            Typeface tf = ResourcesCompat.getFont(ctx, R.font.inter_bold);
            t.setTypeface(tf == null ? Typeface.DEFAULT_BOLD : tf);
            float baseline = cy - (t.descent() + t.ascent()) / 2f;
            c.drawText(String.valueOf(indice + 1), cx, baseline, t);
        }
        return bmp;
    }

    /** Flecha de rumbo (apunta hacia arriba; se rota con el bearing) para la navegación. */
    public static Bitmap bitmapFlecha(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int size = Math.round(44 * d);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size / 2f, cy = size / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        c.drawCircle(cx, cy, 15 * d, p);
        p.setColor(ContextCompat.getColor(ctx, R.color.primary));
        c.drawCircle(cx, cy, 13 * d, p);
        Path flecha = new Path();
        flecha.moveTo(cx, cy - 9 * d);
        flecha.lineTo(cx + 7 * d, cy + 7 * d);
        flecha.lineTo(cx, cy + 3.5f * d);
        flecha.lineTo(cx - 7 * d, cy + 7 * d);
        flecha.close();
        p.setColor(Color.WHITE);
        p.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(flecha, p);
        return bmp;
    }

    private static Paint fill(Paint base) {
        Paint p = new Paint(base);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    public static int dp(Context ctx, int dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }
}
