package com.example.smartroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.DatosEtiqueta;
import com.example.smartroute.util.EtiquetaParser;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class EtiquetaParserTest {

    @Test
    public void etiquetaEspanolaTipica() {
        String ocr = String.join("\n",
                "TRANSPORTES ACME S.L.",
                "REMITENTE: ALMACEN CENTRAL",
                "POLIGONO INDUSTRIAL SUR 4",
                "28914 LEGANES",
                "DESTINATARIO:",
                "JUAN PEREZ GARCIA",
                "CALLE MAYOR 12, 3ºA",
                "28013 MADRID",
                "TEL: 611 22 33 44",
                "Nº ENVIO: 1234567890123",
                "PESO: 2,5 KG");
        DatosEtiqueta d = EtiquetaParser.parsear(ocr, null);

        assertEquals("Calle Mayor 12, 3ºA", d.direccion);
        assertEquals("28013 Madrid", d.zona);
        assertEquals("Juan Perez Garcia", d.destinatario);
        assertEquals("+34611223344", d.telefono);
        assertEquals("1234567890123", d.codigo);
        assertTrue(d.tieneDireccion());
        assertEquals("Calle Mayor 12, 3ºA, 28013 Madrid", d.consultaGeocoder());
    }

    @Test
    public void ignoraElBloqueDelRemitente() {
        String ocr = String.join("\n",
                "REMITENTE",
                "TIENDA ONLINE SL",
                "AVENIDA DE LA INDUSTRIA 100",
                "08820 EL PRAT DE LLOBREGAT",
                "ENTREGAR A: MARIA LOPEZ SANZ",
                "AV. LIBERTAD 45, BAJO B",
                "28012 MADRID");
        DatosEtiqueta d = EtiquetaParser.parsear(ocr, null);

        // La dirección y el CP deben ser los del destinatario, no los del remitente
        assertEquals("Av. Libertad 45, Bajo B", d.direccion);
        assertEquals("28012 Madrid", d.zona);
        assertEquals("Maria Lopez Sanz", d.destinatario);
    }

    @Test
    public void qrConJson() {
        String qr = "{\"nombre\":\"Ana Ruiz\",\"direccion\":\"C/ Rosales 8, 2ºC\",\"cp\":\"28005\","
                + "\"ciudad\":\"Madrid\",\"telefono\":\"622334455\",\"tracking\":\"ES9988776655\"}";
        DatosEtiqueta d = EtiquetaParser.parsear(null, Collections.singletonList(qr));

        assertEquals("Ana Ruiz", d.destinatario);
        assertEquals("C/ Rosales 8, 2ºC", d.direccion);
        assertEquals("28005 Madrid", d.zona);
        assertEquals("+34622334455", d.telefono);
        assertEquals("ES9988776655", d.codigo);
    }

    @Test
    public void qrConParesClaveValor() {
        String qr = "NOMBRE=LUIS FERNANDEZ;DIRECCION=Plaza España 3;CP=28015;CIUDAD=MADRID;TEL=699112233";
        DatosEtiqueta d = EtiquetaParser.parsear(null, Collections.singletonList(qr));

        assertEquals("Plaza España 3", d.direccion);
        assertEquals("28015 MADRID", d.zona);
        assertEquals("+34699112233", d.telefono);
        assertNotNull(d.destinatario);
    }

    @Test
    public void codigoDeBarrasSimpleSeGuardaComoEnvio() {
        DatosEtiqueta d = EtiquetaParser.parsear(null, Collections.singletonList("0034567890123456"));
        assertEquals("0034567890123456", d.codigo);
        assertFalse(d.tieneDireccion());
        assertTrue(d.esUtil()); // sirve para identificar el paquete aunque falte la dirección
    }

    @Test
    public void codigoYTextoSeCombinan() {
        String ocr = "DESTINATARIO: PEDRO SANCHEZ\nCALLE SAN JUAN 5, 3ºA\n28025 MADRID";
        DatosEtiqueta d = EtiquetaParser.parsear(ocr, Arrays.asList("PKG-TRACK-4477"));

        assertEquals("PKG-TRACK-4477", d.codigo);          // del código de barras
        assertEquals("Calle San Juan 5, 3ºA", d.direccion); // del texto
        assertEquals("Pedro Sanchez", d.destinatario);
    }

    @Test
    public void reconoceDistintosTiposDeVia() {
        String[][] casos = {
                {"PASEO DE LA CASTELLANA 200", "Paseo De La Castellana 200"},
                {"CARRER DE BALMES 12", "Carrer De Balmes 12"},
                {"CTRA. DE VALENCIA KM 3", "Ctra. De Valencia Km 3"},
                {"Travesía del Pilar 4", "Travesía del Pilar 4"},
        };
        for (String[] caso : casos) {
            DatosEtiqueta d = EtiquetaParser.parsear("MARIA GOMEZ RUIZ\n" + caso[0] + "\n28001 MADRID", null);
            assertEquals(caso[1], d.direccion);
        }
    }

    @Test
    public void noConfundeCodigoPostalConOtrosNumeros() {
        // 99999 no es un CP español válido; 28013 sí
        DatosEtiqueta d = EtiquetaParser.parsear("REF 99999\nCALLE MAYOR 12\n28013 MADRID", null);
        assertEquals("28013 Madrid", d.zona);
    }

    @Test
    public void etiquetaSinDatosUtiles() {
        DatosEtiqueta d = EtiquetaParser.parsear("GRACIAS POR SU COMPRA", null);
        assertFalse(d.esUtil());
    }

    @Test
    public void reconoceViasAbreviadasConSigno() {
        String[][] casos = {
                {"C/ MAYOR 12, 3A", "C/ Mayor 12, 3A"},
                {"C/MAYOR 12", "C/Mayor 12"},
                {"C. MAYOR 12", "C. Mayor 12"},
                {"PL. MAYOR 12", "Pl. Mayor 12"},
                {"Pº DELICIAS 7", "Pº Delicias 7"},
                {"DIRECCION: CALLE MAYOR 12", "Calle Mayor 12"},
                {"Dirección de entrega: C/ Mayor 12", "C/ Mayor 12"},
        };
        for (String[] caso : casos) {
            DatosEtiqueta d = EtiquetaParser.parsear("JUAN PEREZ GARCIA\n" + caso[0] + "\n28013 MADRID", null);
            assertEquals(caso[1], d.direccion);
            assertEquals("Juan Perez Garcia", d.destinatario);
        }
    }

    @Test
    public void siglasYNombresConInicialNoSonUnaCalle() {
        for (String linea : new String[]{"C.P. 28013", "C.O.D. 35 EUR", "C. GARCIA LOPEZ", "POR FAVOR LLAMAR 2 VECES"}) {
            assertNull(linea, EtiquetaParser.parsear(linea, null).direccion);
        }
    }

    @Test
    public void unTransportistaConDNoTapaAlRemitente() {
        for (String empresa : new String[]{"DHL EXPRESS", "D.H.L. EXPRESS", "SRL TRANSPORTES"}) {
            String ocr = String.join("\n", empresa,
                    "REMITENTE: D. LUIS SANZ", "D. LUIS SANZ", "CALLE INDUSTRIA 4", "28914 LEGANES",
                    "DESTINATARIO: JUAN PEREZ GARCIA", "CALLE MAYOR 12", "28013 MADRID");
            DatosEtiqueta d = EtiquetaParser.parsear(ocr, null);
            assertEquals("Calle Mayor 12", d.direccion);
            assertEquals("28013 Madrid", d.zona);
            assertEquals("Juan Perez Garcia", d.destinatario);
        }
    }

    @Test
    public void elNombreSaleEnteroYSinTratamiento() {
        String[][] casos = {
                {"DANIEL GARCIA RUIZ", "Daniel Garcia Ruiz"},
                {"SRA. ANA RUIZ", "Ana Ruiz"},
                {"D. PEDRO SANZ", "Pedro Sanz"},
        };
        for (String[] caso : casos) {
            assertEquals(caso[1], EtiquetaParser.parsear(
                    "DESTINATARIO:\n" + caso[0] + "\nCALLE MAYOR 12\n28013 MADRID", null).destinatario);
            assertEquals(caso[1], EtiquetaParser.parsear(
                    "DESTINATARIO: " + caso[0] + "\nCALLE MAYOR 12\n28013 MADRID", null).destinatario);
        }
    }

    @Test
    public void elNumeroDeEnvioNoSeConfundeConUnTelefono() {
        DatosEtiqueta d = EtiquetaParser.parsear(
                "ENVIO 1234698765432\nJUAN PEREZ GARCIA\nCALLE MAYOR 12\nTEL 34 611223344", null);
        assertEquals("+34611223344", d.telefono);
    }

    @Test
    public void mismoPortalSiSoloCambiaElPiso() {
        String[][] iguales = {
                {"Calle Mayor 12", "Calle Mayor 12, 3º A"},
                {"Calle Mayor 12, 3ºA", "calle mayor, 12 piso 4 puerta 2"},
                {"Calle Mayor 12, 3º izq., 28013 Madrid", "Calle Mayor 12, Bajo, 28013 Madrid"},
                {"Calle 12 de Octubre 5, 1º", "Calle 12 de Octubre 5"},
        };
        for (String[] c : iguales) assertTrue(c[1], EtiquetaParser.mismoPortal(c[0], c[1]));
        String[][] distintas = {
                {"Calle Mayor 12", "Calle Mayor 14"},
                {"Calle Mayor 12", "Calle Mayor 123"},
                {"Calle Mayor 12, Madrid", "Calle Mayor 12, Getafe"},
                {"Calle Mayor 12", "Calle Mayor 12 B"},
                {"Calle Mayor 12", "Calle Mayor 12-14"},
                {"Calle 12 de Octubre 5", "Calle 12 de Octubre 9"},
                {"Calle 3, 4", "Calle 3, 6"},
                {"Calle Mayor", "Calle Mayor"},
                {null, "Calle Mayor 12"},
        };
        for (String[] c : distintas) assertFalse(c[1], EtiquetaParser.mismoPortal(c[0], c[1]));
    }
}
