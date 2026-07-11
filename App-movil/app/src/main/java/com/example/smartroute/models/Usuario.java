package com.example.smartroute.models;

import java.io.Serializable;

/** Repartidor que usa la app. */
public class Usuario implements Serializable {

    private Long id;
    private String nombre;
    private String apellido_1;
    private String apellido_2;
    private String email;
    private String telefono;
    private String ciudad;

    public Usuario() {
    }

    public Usuario(Long id, String nombre, String apellido_1, String apellido_2,
                   String email, String telefono, String ciudad) {
        this.id = id;
        this.nombre = nombre;
        this.apellido_1 = apellido_1;
        this.apellido_2 = apellido_2;
        this.email = email;
        this.telefono = telefono;
        this.ciudad = ciudad;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getApellido_1() {
        return apellido_1;
    }

    public void setApellido_1(String apellido_1) {
        this.apellido_1 = apellido_1;
    }

    public String getApellido_2() {
        return apellido_2;
    }

    public void setApellido_2(String apellido_2) {
        this.apellido_2 = apellido_2;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getCiudad() {
        return ciudad;
    }

    public void setCiudad(String ciudad) {
        this.ciudad = ciudad;
    }

    /** "Miguel Ángel" + "R." → "Miguel Ángel R." */
    public String getNombreCorto() {
        String n = nombre == null ? "" : nombre.trim();
        if (apellido_1 != null && !apellido_1.isEmpty()) {
            n += " " + apellido_1.charAt(0) + ".";
        }
        return n;
    }

    /** Iniciales para el avatar ("MA"). */
    public String getIniciales() {
        StringBuilder sb = new StringBuilder();
        if (nombre != null) {
            for (String parte : nombre.trim().split("\\s+")) {
                if (!parte.isEmpty()) sb.append(Character.toUpperCase(parte.charAt(0)));
                if (sb.length() == 2) break;
            }
        }
        if (sb.length() < 2 && apellido_1 != null && !apellido_1.isEmpty()) {
            sb.append(Character.toUpperCase(apellido_1.charAt(0)));
        }
        return sb.toString();
    }
}
