package com.example.smartroute.data;

import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.Usuario;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;

/** Datos de ejemplo: las 8 paradas del prototipo (INITIAL_STOPS) con coordenadas reales de Madrid. */
public final class DatosSemilla {

    private DatosSemilla() {
    }

    public static Usuario usuarioDemo() {
        return new Usuario(1L, "Miguel Ángel", "Rodríguez", "", "miguel@smartroute.app", "+34 600 000 000", "Madrid");
    }

    /** Repartidores de prueba. Ids a partir de 101 para no chocar con el usuario migrado (id 1). */
    public static java.util.List<Usuario> usuariosDemo() {
        java.util.List<Usuario> l = new java.util.ArrayList<>();
        l.add(new Usuario(101L, "Miguel Ángel", "Rodríguez", "", "miguel@smartroute.app", "+34 600 100 101", "Madrid"));
        l.add(new Usuario(102L, "Lucía", "Fernández", "Soler", "lucia@smartroute.app", "+34 600 100 102", "Barcelona"));
        l.add(new Usuario(103L, "Javier", "Gómez", "Ruiz", "javier@smartroute.app", "+34 600 100 103", "Valencia"));
        return l;
    }

    public static Ruta rutaDemo() {
        Ruta ruta = new Ruta(1L, "Ruta Madrid centro", "Reparto de mañana", "Madrid",
                "Calle Mayor 12", "Paseo Norte 77", new Date());

        Parada p1 = new Parada(1L, "PKG-001", "Carlos Ruiz", "Calle Mayor 12, 3ºA", "Centro, 28013", 40.4160, -3.7076, "09:00");
        p1.setTelefono("+34 611 111 111");
        p1.setCodigoPuerta("1684");
        p1.setNota("El destinatario no está en casa hoy, deja el paquete en portería si es posible.");
        p1.setLocalizadores(Arrays.asList("Grande", "Bolso", "Del.Der."));

        Parada p2 = new Parada(2L, "PKG-002", "Ana López", "Av. Libertad 45, Bajo B", "Lavapiés, 28012", 40.4090, -3.7010, "09:24");
        p2.setTelefono("+34 622 222 222");
        p2.setLocalizadores(Arrays.asList("Mediano", "Del.Izq."));

        Parada p3 = new Parada(3L, "PKG-003", "José Martín", "C/ Rosales 8, 2ºC", "Arganzuela, 28005", 40.4000, -3.7000, "09:41");
        p3.setTelefono("+34 633 333 333");
        p3.setCodigoPuerta("2210");
        p3.setLocalizadores(Arrays.asList("Grande", "Bolso", "Del.Der."));
        p3.setNumPaquetes(2);

        Parada p4 = new Parada(4L, "PKG-004", "María García", "Plaza España 3, 1ºD", "Malasaña, 28015", 40.4238, -3.7122, "09:52");
        p4.setLocalizadores(Arrays.asList("Pequeño", "Tras."));

        Parada p5 = new Parada(5L, "PKG-005", "Luis Fernández", "C/ Olivos 22, Local", "Salamanca, 28006", 40.4270, -3.6830, "10:21");
        p5.setTipo(Parada.Tipo.RECOGIDA);
        p5.setLocalizadores(Collections.singletonList("Sobre"));

        Parada p6 = new Parada(6L, "PKG-006", "Sara Pérez", "Av. Real 100, 4ºB", "Retiro, 28009", 40.4150, -3.6800, "10:32");
        p6.setLocalizadores(Arrays.asList("Mediano", "Del.Der."));

        Parada p7 = new Parada(7L, "PKG-007", "Pedro Sánchez", "C/ San Juan 5, 3ºA", "Carabanchel, 28025", 40.3900, -3.7280, "11:02");
        p7.setLocalizadores(Arrays.asList("Grande", "Tras."));
        p7.setNumPaquetes(3);

        Parada p8 = new Parada(8L, "PKG-008", "Elena Torres", "Paseo Norte 77, 2ºC", "Tetuán, 28029", 40.4600, -3.6990, "11:30");
        p8.setLocalizadores(Arrays.asList("Pequeño", "Bolso"));

        ruta.getParadas().addAll(Arrays.asList(p1, p2, p3, p4, p5, p6, p7, p8));
        return ruta;
    }
}
