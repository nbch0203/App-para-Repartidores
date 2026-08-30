package com.example.smartroute.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.Usuario;

/**
 * Lleva los datos de la versión de un solo repartidor (ruta.json + usuario.json en la raíz) a la
 * estructura por usuario. Se ejecuta una vez y nunca borra nada: los ficheros viejos se renombran
 * a .bak por si hubiera que recuperarlos.
 */
public final class MigracionUsuarios {

    private static final String TAG = "MigracionUsuarios";
    public static final String KEY_HECHA = "migracion_v2_hecha";
    private static final String CLAVE_TARIFA_LEGADO = "tarifa_entrega_centimos";
    /** Id que se asigna al repartidor que ya estaba usando la app (los de prueba van del 101 en adelante). */
    private static final long ID_USUARIO_MIGRADO = 1L;

    private MigracionUsuarios() {
    }

    public static void ejecutarSiHaceFalta(Context ctx, AlmacenJson almacen, RepositorioUsuarios usuarios,
                                           Sesion sesion, SharedPreferences prefs) {
        // La segunda condición protege de una restauración de copia de seguridad que devuelva los
        // ficheros antiguos junto con el flag ya puesto a true.
        if (prefs.getBoolean(KEY_HECHA, false) && almacen.existe("usuarios.json")) return;

        try {
            Serializacion legado = new Serializacion(ctx);
            Usuario usuario = legado.cargarUsuario();
            Ruta ruta = legado.cargarRuta();

            usuarios.sembrarSiVacio();

            if (usuario == null && ruta == null) {
                // Instalación nueva: no hay nada que migrar y no se abre sesión automáticamente.
                prefs.edit().putBoolean(KEY_HECHA, true).apply();
                return;
            }
            if (usuario == null) usuario = DatosSemilla.usuarioDemo();
            if (usuario.getId() == null) usuario = conId(usuario);
            final long uid = usuario.getId();
            usuarios.guardar(usuario);

            RepositorioRutas rutas = new RepositorioRutas(almacen, uid);
            if (ruta != null) {
                if (ruta.getId() == null) ruta.setId(1L);
                rutas.guardar(ruta);
                rutas.setRutaActivaId(ruta.getId());
            }

            Historial.migrarLegado(almacen, uid, ruta == null ? 0 : ruta.getId());

            // AlmacenJson no lanza si falla la escritura (p. ej. disco lleno): se relee antes de
            // retirar los originales
            if (usuarios.buscar(uid) == null || (ruta != null && rutas.cargar(ruta.getId()) == null)
                    || (almacen.existe("historial.json")
                    && !almacen.existe(RepositorioRutas.carpeta(uid) + "/historial.json"))) {
                throw new IllegalStateException("no se pudieron escribir los datos migrados");
            }
            almacen.renombrar("historial.json", "historial.json.bak");

            int tarifa = prefs.getInt(CLAVE_TARIFA_LEGADO, 0);
            if (tarifa > 0) {
                prefs.edit().putInt(Preferencias.claveTarifa(uid), tarifa).remove(CLAVE_TARIFA_LEGADO).apply();
            }

            almacen.renombrar("ruta.json", "ruta.json.bak");
            almacen.renombrar("usuario.json", "usuario.json.bak");

            sesion.entrar(uid);
            prefs.edit().putBoolean(KEY_HECHA, true).apply();
            Log.i(TAG, "Datos migrados al usuario " + uid);
        } catch (Exception e) {
            // Si algo sale mal, los ficheros originales siguen en su sitio: mejor arrancar en el
            // selector de usuario que dejar la app rota.
            Log.e(TAG, "La migración falló; se conserva el formato antiguo", e);
        }
    }

    /** El usuario legado no tenía setId, así que se recrea con el id asignado. */
    private static Usuario conId(Usuario u) {
        return new Usuario(ID_USUARIO_MIGRADO, u.getNombre(), u.getApellido_1(), u.getApellido_2(),
                u.getEmail(), u.getTelefono(), u.getCiudad());
    }
}
