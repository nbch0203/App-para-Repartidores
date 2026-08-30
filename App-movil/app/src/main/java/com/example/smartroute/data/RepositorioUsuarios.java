package com.example.smartroute.data;

import androidx.annotation.Nullable;

import com.example.smartroute.models.Usuario;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;

/** Los perfiles de repartidor guardados en el móvil (usuarios.json). */
public class RepositorioUsuarios {

    private static final String FICHERO = "usuarios.json";

    private final AlmacenJson almacen;

    public RepositorioUsuarios(AlmacenJson almacen) {
        this.almacen = almacen;
    }

    public synchronized List<Usuario> listar() {
        List<Usuario> l = almacen.leer(FICHERO, new TypeToken<ArrayList<Usuario>>() {
        }.getType());
        return l == null ? new ArrayList<>() : l;
    }

    @Nullable
    public synchronized Usuario buscar(long id) {
        for (Usuario u : listar()) {
            if (u.getId() != null && u.getId() == id) return u;
        }
        return null;
    }

    /** Inserta o reemplaza por id y reescribe el índice. */
    public synchronized void guardar(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) return;
        List<Usuario> todos = listar();
        boolean sustituido = false;
        for (int i = 0; i < todos.size(); i++) {
            Long id = todos.get(i).getId();
            if (id != null && id.equals(usuario.getId())) {
                todos.set(i, usuario);
                sustituido = true;
                break;
            }
        }
        if (!sustituido) todos.add(usuario);
        almacen.guardar(FICHERO, todos);
    }

    public synchronized Usuario crear(String nombre, String apellido, String ciudad, String telefono) {
        long max = 0;
        for (Usuario u : listar()) {
            if (u.getId() != null && u.getId() > max) max = u.getId();
        }
        long id = max + 1;
        // Una carpeta sin perfil es de alguien cuyo usuarios.json se perdió: no se hereda
        while (almacen.existe(RepositorioRutas.carpeta(id))) id++;
        Usuario nuevo = new Usuario(id, nombre, apellido, "", "", telefono, ciudad);
        guardar(nuevo);
        return nuevo;
    }

    /** Borra el perfil y toda su carpeta de datos (rutas e historial). */
    public synchronized void borrar(long id) {
        List<Usuario> todos = listar();
        for (int i = 0; i < todos.size(); i++) {
            Long uid = todos.get(i).getId();
            if (uid != null && uid == id) {
                todos.remove(i);
                break;
            }
        }
        almacen.guardar(FICHERO, todos);
        almacen.borrarCarpeta("u" + id);
    }

    /** Si no hay ningún perfil, crea los de prueba para poder entrar al instante. */
    public synchronized void sembrarSiVacio() {
        if (!listar().isEmpty()) return;
        almacen.guardar(FICHERO, new ArrayList<>(DatosSemilla.usuariosDemo()));
    }
}
