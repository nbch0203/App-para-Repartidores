package com.example.smartroute.ui.resumen;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;

import com.example.smartroute.R;

/**
 * Gráfica de área "Entregas esta semana" (AreaChart de recharts del prototipo) dibujada con Canvas:
 * curva suave con degradado del color primario, eje X con los días y eje Y con 0 / máximo.
 */
public class GraficaSemanalView extends View {

    private int[] valores = {85, 110, 95, 140, 180, 200, 120};
    private String[] etiquetas = {"Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Hoy"};

    private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint relleno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint punto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path camino = new Path();
    private final Path area = new Path();
    private final float[] xs = new float[16];
    private final float[] ys = new float[16];
    private int colorPrimario;
    private float gradTop = -1, gradBottom = -1;

    public GraficaSemanalView(Context context) {
        this(context, null);
    }

    public GraficaSemanalView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float d = getResources().getDisplayMetrics().density;
        colorPrimario = ContextCompat.getColor(context, R.color.primary);
        linea.setStyle(Paint.Style.STROKE);
        linea.setStrokeWidth(2 * d);
        linea.setStrokeCap(Paint.Cap.ROUND);
        linea.setStrokeJoin(Paint.Join.ROUND);
        linea.setColor(colorPrimario);
        relleno.setStyle(Paint.Style.FILL);
        texto.setColor(ContextCompat.getColor(context, R.color.muted));
        texto.setTextSize(10 * d);
        texto.setTextAlign(Paint.Align.CENTER);
        if (!isInEditMode()) {
            texto.setTypeface(ResourcesCompat.getFont(context, R.font.inter_regular));
        }
        punto.setStyle(Paint.Style.FILL);
        punto.setColor(colorPrimario);
    }

    public void setDatos(int[] valores, String[] etiquetas) {
        this.valores = valores;
        this.etiquetas = etiquetas;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < valores.length && i < etiquetas.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(etiquetas[i]).append(' ').append(valores[i]);
        }
        setContentDescription(getContext().getString(R.string.cd_weekly_chart, sb));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (valores == null || valores.length < 2) return;
        float d = getResources().getDisplayMetrics().density;
        float izq = getPaddingLeft() + 22 * d;   // hueco para el eje Y
        // La última etiqueta va centrada en el último punto: hace falta media etiqueta a la derecha
        float der = getWidth() - getPaddingRight()
                - Math.max(4 * d, texto.measureText(etiquetas[etiquetas.length - 1]) / 2);
        float arriba = getPaddingTop() + 4 * d;
        float abajo = getHeight() - getPaddingBottom() - 16 * d; // hueco para el eje X

        int max = 1;
        for (int v : valores) max = Math.max(max, v);
        int n = valores.length;
        float paso = (der - izq) / (n - 1);

        if (n > xs.length) return; // la vista está pensada para una semana
        for (int i = 0; i < n; i++) {
            xs[i] = izq + i * paso;
            ys[i] = abajo - (abajo - arriba) * valores[i] / max;
        }

        // Curva monótona suave (equivalente a type="monotone")
        camino.reset();
        camino.moveTo(xs[0], ys[0]);
        for (int i = 0; i < n - 1; i++) {
            float cx = (xs[i] + xs[i + 1]) / 2f;
            camino.cubicTo(cx, ys[i], cx, ys[i + 1], xs[i + 1], ys[i + 1]);
        }
        area.reset();
        area.addPath(camino);
        area.lineTo(xs[n - 1], abajo);
        area.lineTo(xs[0], abajo);
        area.close();

        if (gradTop != arriba || gradBottom != abajo) { // solo se recrea si cambia el tamaño
            gradTop = arriba;
            gradBottom = abajo;
            relleno.setShader(new LinearGradient(0, arriba, 0, abajo,
                    ColorUtils.setAlphaComponent(colorPrimario, 0x4D),
                    ColorUtils.setAlphaComponent(colorPrimario, 0x00), Shader.TileMode.CLAMP));
        }
        c.drawPath(area, relleno);
        c.drawPath(camino, linea);
        c.drawCircle(xs[n - 1], ys[n - 1], 3 * d, punto);

        // Ejes
        texto.setTextAlign(Paint.Align.RIGHT);
        texto.setTextSize(9 * d);
        c.drawText(String.valueOf(max), izq - 6 * d, arriba + 4 * d, texto);
        c.drawText("0", izq - 6 * d, abajo + 3 * d, texto);
        texto.setTextAlign(Paint.Align.CENTER);
        texto.setTextSize(10 * d);
        for (int i = 0; i < n && i < etiquetas.length; i++) {
            c.drawText(etiquetas[i], xs[i], getHeight() - getPaddingBottom() - 2 * d, texto);
        }
    }
}
