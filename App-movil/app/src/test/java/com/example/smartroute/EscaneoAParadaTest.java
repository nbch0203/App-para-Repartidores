package com.example.smartroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.DatosEtiqueta;
import com.example.smartroute.models.Parada;
import com.example.smartroute.util.EtiquetaParser;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Comprueba la cadena completa del escaneo: etiqueta → datos → parada con los cuatro campos que
 * necesita el repartidor (dirección, nº de paquete, destinatario y teléfono para poder llamar).
 */
public class EscaneoAParadaTest {

    /** Teléfono en formato internacional: es lo que necesita el intent de llamada. */
    private static void assertLlamable(String telefono) {
        assertNotNull("falta el teléfono", telefono);
        assertTrue("teléfono no marcable: " + telefono, telefono.matches("\\+34[6-9]\\d{8}"));
    }

    private static Parada paradaDe(DatosEtiqueta d) {
        return Parada.desdeEtiqueta(7L, d.codigo, "PKG-007", d.destinatario, d.direccion, d.zona, d.telefono, null, null);
    }

    @Test
    public void qrConTodosLosDatos() {
        String qr = "{\"tracking\":\"ES123456789ES\",\"nombre\":\"Juan Pérez García\","
                + "\"direccion\":\"Calle Mayor 12, 3ºA\",\"cp\":\"28013\",\"ciudad\":\"Madrid\","
                + "\"telefono\":\"611223344\"}";
        Parada p = paradaDe(EtiquetaParser.parsear(null, Collections.singletonList(qr)));

        assertEquals("Calle Mayor 12, 3ºA", p.getDireccion());   // dirección del paquete
        assertEquals("ES123456789ES", p.getCodigo());            // nº de paquete
        assertEquals("Juan Pérez García", p.getDestinatario());  // destinatario
        assertLlamable(p.getTelefono());                         // teléfono para llamar
        assertEquals("28013 Madrid", p.getZona());
    }

    @Test
    public void codigoDeBarrasMasTextoImpreso() {
        // Caso habitual: el código de barras trae el envío y el resto se lee del texto de la etiqueta
        String ocr = String.join("\n",
                "REMITENTE: TIENDA SL",
                "AVDA DE LA INDUSTRIA 100",
                "08820 EL PRAT",
                "DESTINATARIO: MARIA LOPEZ SANZ",
                "AV. LIBERTAD 45, BAJO B",
                "28012 MADRID",
                "TELF 622 33 44 55");
        Parada p = paradaDe(EtiquetaParser.parsear(ocr, Collections.singletonList("8412345678905")));

        assertEquals("8412345678905", p.getCodigo());
        assertEquals("Av. Libertad 45, Bajo B", p.getDireccion());
        assertEquals("Maria Lopez Sanz", p.getDestinatario());
        assertEquals("28012 Madrid", p.getZona());
        assertLlamable(p.getTelefono());
    }

    @Test
    public void qrConParesClaveValorYTelefonoConPrefijo() {
        String qr = "DESTINATARIO=ANA RUIZ;DIRECCION=C/ Rosales 8, 2ºC;CP=28005;CIUDAD=MADRID;"
                + "TEL=+34 633 44 55 66;ENVIO=PKG-ABC-99";
        Parada p = paradaDe(EtiquetaParser.parsear(null, Collections.singletonList(qr)));

        assertEquals("C/ Rosales 8, 2ºC", p.getDireccion());
        assertEquals("PKG-ABC-99", p.getCodigo());
        assertLlamable(p.getTelefono());
        assertNotNull(p.getDestinatario());
    }

    @Test
    public void sinCodigoLeidoSeUsaLaReferenciaCorrelativa() {
        DatosEtiqueta d = EtiquetaParser.parsear("PEDRO SANCHEZ MORA\nCALLE SAN JUAN 5\n28025 MADRID", null);
        Parada p = paradaDe(d);

        assertEquals("PKG-007", p.getCodigo());  // no venía nº de envío en la etiqueta
        assertEquals("Calle San Juan 5", p.getDireccion());
        assertEquals("Pedro Sanchez Mora", p.getDestinatario());
    }

    @Test
    public void varioscodigosEnLaMismaEtiqueta() {
        // Las etiquetas llevan a menudo un QR con datos y un code128 con el tracking
        String qr = "{\"direccion\":\"Plaza España 3, 1ºD\",\"cp\":\"28015\",\"ciudad\":\"Madrid\"}";
        DatosEtiqueta d = EtiquetaParser.parsear("MARIA GARCIA LOPEZ\nTEL 699887766", Arrays.asList(qr, "LB123456789ES"));
        Parada p = paradaDe(d);

        assertEquals("Plaza España 3, 1ºD", p.getDireccion());
        assertEquals("LB123456789ES", p.getCodigo());
        assertLlamable(p.getTelefono());
        assertEquals("Maria Garcia Lopez", p.getDestinatario());
    }
}
