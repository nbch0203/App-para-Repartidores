package com.example.smartroute.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ContactoTest {

    @Test
    public void whatsappLlevaSiemprePrefijoYSinMas() {
        for (String escrito : new String[]{"611 22 33 44", "611-223-344", "+34 611223344", "0034 611 223 344", "34611223344"}) {
            assertEquals(escrito, "34611223344", Contacto.numeroWhatsapp(escrito));
        }
    }

    @Test
    public void whatsappRespetaOtrosPaises() {
        assertEquals("351912345678", Contacto.numeroWhatsapp("+351 912 345 678"));
        assertEquals("351912345678", Contacto.numeroWhatsapp("00351 912 345 678"));
    }
}
