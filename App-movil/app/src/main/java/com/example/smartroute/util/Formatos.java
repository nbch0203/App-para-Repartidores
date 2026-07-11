package com.example.smartroute.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Formateo de fechas/horas en español (equivale a toLocaleDateString("es-ES", …) del prototipo). */
public final class Formatos {

    public static final Locale ES = new Locale("es", "ES");

    private Formatos() {
    }

    /** "09:41" */
    public static String hora(Date d) {
        return new SimpleDateFormat("HH:mm", ES).format(d);
    }

    /** "19 de septiembre de 2026" */
    public static String fechaLarga(Date d) {
        return new SimpleDateFormat("d 'de' MMMM 'de' yyyy", ES).format(d);
    }

    /** "sábado, 19 de septiembre" */
    public static String fechaConDia(Date d) {
        return new SimpleDateFormat("EEEE, d 'de' MMMM", ES).format(d);
    }

    /** "19/9, 09:41" */
    public static String fechaCorta(Date d) {
        return new SimpleDateFormat("d/M, HH:mm", ES).format(d);
    }

    /** "12,4" (un decimal) */
    public static String km(double km) {
        return String.format(ES, "%.1f", km);
    }

    /**
     * Tarifa escrita por el repartidor ("0,85" o "0.85") en céntimos.
     *
     * @return 0 si está vacía (sin tarifa) o -1 si no es un importe entre 0 y 100 €
     */
    public static int tarifaCentimos(String texto) {
        String t = texto.trim().replace(',', '.');
        if (t.isEmpty()) return 0;
        try {
            double euros = Double.parseDouble(t);
            return euros >= 0 && euros <= 100 ? (int) Math.round(euros * 100) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Devuelve "HH:mm" de {@code base} + {@code minutos}. */
    public static String sumarMinutos(Date base, int minutos) {
        Calendar c = Calendar.getInstance(ES);
        c.setTime(base);
        c.add(Calendar.MINUTE, minutos);
        return hora(c.getTime());
    }
}
