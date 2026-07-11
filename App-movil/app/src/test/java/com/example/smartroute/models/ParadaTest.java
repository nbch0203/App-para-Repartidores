package com.example.smartroute.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ParadaTest {

    /** Recorre los campos por reflexión: uno nuevo que no se copie se perdería al editar la parada. */
    @Test
    public void clonarCopiaTodosLosCampos() throws Exception {
        Parada vacia = new Parada();
        Parada original = new Parada();
        for (Field f : campos()) {
            f.set(original, valorDistinto(f, f.get(vacia)));
            assertNotEquals("El test no rellena " + f.getName(), f.get(vacia), f.get(original));
        }

        Parada copia = original.clonar();

        for (Field f : campos()) {
            assertEquals("clonar() no copia " + f.getName(), f.get(original), f.get(copia));
        }
        assertNotSame(original.getLocalizadores(), copia.getLocalizadores());
    }

    private static List<Field> campos() {
        List<Field> campos = new ArrayList<>();
        for (Field f : Parada.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
            f.setAccessible(true);
            campos.add(f);
        }
        return campos;
    }

    private static Object valorDistinto(Field f, Object porDefecto) {
        Class<?> t = f.getType();
        if (t == String.class) return "valor de " + f.getName();
        if (t == int.class) return 77;
        if (t == long.class || t == Long.class) return 77L;
        if (t == Double.class) return 7.7;
        if (t == List.class) return new ArrayList<>(Collections.singletonList("Grande"));
        if (t.isEnum()) {
            for (Object v : t.getEnumConstants()) if (v != porDefecto) return v;
        }
        throw new AssertionError("Añade un valor de prueba para el tipo de " + f.getName() + ": " + t);
    }
}
