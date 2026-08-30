package com.example.smartroute.data;

import androidx.annotation.Nullable;

import com.example.smartroute.models.FichaRuta;
import com.example.smartroute.models.IndiceRutas;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;
import com.example.smartroute.models.Usuario;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Las rutas guardadas de UN repartidor: una carpeta por usuario y un fichero por ruta. */
public class RepositorioRutas {

    private final AlmacenJson almacen;
    private final long usuarioId;
    /** Rutas borradas: una escritura en segundo plano que llegue tarde no debe recrearlas. */
    private final Set<Long> borradas = new HashSet<>();

    public RepositorioRutas(AlmacenJson almacen, long usuarioId) {
        this.almacen = almacen;
        this.usuarioId = usuarioId;
    }

    // ---- Nombres de fichero (único sitio donde se construyen) ----

    public static String carpeta(long usuarioId) {
        return "u" + usuarioId;
    }

    public static String ficheroIndice(long usuarioId) {
        return carpeta(usuarioId) + "/rutas.json";
    }

    public static String ficheroRuta(long usuarioId, long rutaId) {
        return carpeta(usuarioId) + "/ruta_" + rutaId + ".json";
    }

    // ---- Índice ----

    /** El índice nunca es la verdad última: si falta o está corrupto se rehace desde los ficheros. */
    public synchronized IndiceRutas indice() {
        IndiceRutas i = almacen.leer(ficheroIndice(usuarioId), IndiceRutas.class);
        if (i == null || i.getRutas().isEmpty()) {
            IndiceRutas rehecho = reconstruirIndice();
            if (!rehecho.getRutas().isEmpty()) {
                if (i != null && i.getRutaActivaId() > 0) rehecho.setRutaActivaId(i.getRutaActivaId());
                guardarIndice(rehecho);
                return rehecho;
            }
        }
        return i == null ? new IndiceRutas() : i;
    }

    private synchronized void guardarIndice(IndiceRutas i) {
        almacen.guardar(ficheroIndice(usuarioId), i);
    }

    /** Recorre los ruta_*.json de la carpeta y rehace el índice a partir de ellos. */
    private synchronized IndiceRutas reconstruirIndice() {
        IndiceRutas nuevo = new IndiceRutas();
        for (String nombre : almacen.listarFicheros(carpeta(usuarioId))) {
            if (!nombre.startsWith("ruta_") || !nombre.endsWith(".json")) continue;
            Ruta r = almacen.leer(carpeta(usuarioId) + "/" + nombre, Ruta.class);
            if (r == null) continue;
            normalizarId(r, idDeNombre(nombre));
            nuevo.actualizar(FichaRuta.de(r));
        }
        if (!nuevo.getRutas().isEmpty() && nuevo.getRutaActivaId() <= 0) {
            Long primera = nuevo.getRutas().get(0).getId();
            nuevo.setRutaActivaId(primera == null ? 0 : primera);
        }
        return nuevo;
    }

    private static long idDeNombre(String nombre) {
        try {
            return Long.parseLong(nombre.substring("ruta_".length(), nombre.length() - ".json".length()));
        } catch (NumberFormatException e) {
            return 1L;
        }
    }

    /** El JSON antiguo puede traer el id a null: se normaliza para no construir "ruta_null.json". */
    private static void normalizarId(Ruta r, long porDefecto) {
        if (r.getId() == null) r.setId(porDefecto);
    }

    // ---- Consultas ----

    public synchronized List<FichaRuta> listar() {
        return new ArrayList<>(indice().getRutas());
    }

    public synchronized long rutaActivaId() {
        return indice().getRutaActivaId();
    }

    public synchronized void setRutaActivaId(long rutaId) {
        IndiceRutas i = indice();
        i.setRutaActivaId(rutaId);
        guardarIndice(i);
    }

    @Nullable
    public synchronized Ruta cargar(long rutaId) {
        Ruta r = almacen.leer(ficheroRuta(usuarioId, rutaId), Ruta.class);
        if (r != null) normalizarId(r, rutaId);
        return r;
    }

    // ---- Escritura ----

    /** Serializa en el hilo llamante; la escritura puede irse a un hilo de fondo. */
    public String aJson(Ruta r) {
        return almacen.aJson(r);
    }

    /** Escribe una ruta ya serializada y su ficha; se puede llamar desde el hilo de fondo. */
    public synchronized void guardar(FichaRuta ficha, String json) {
        if (borradas.contains(ficha.getId())) return;
        almacen.escribir(ficheroRuta(usuarioId, ficha.getId()), json);
        IndiceRutas i = indice();
        i.actualizar(ficha);
        guardarIndice(i);
    }

    /** Guarda la ruta y refresca su ficha en el índice. */
    public synchronized void guardar(Ruta r) {
        if (r == null) return;
        normalizarId(r, 1L);
        guardar(FichaRuta.de(r), aJson(r));
    }

    private long idNuevo(IndiceRutas i) {
        long id = i.nuevoId();
        borradas.remove(id);
        return id;
    }

    public synchronized Ruta crear(String nombre, String ciudad) {
        IndiceRutas i = indice();
        long id = idNuevo(i);
        Ruta r = new Ruta(id, nombre, "", ciudad, "", "", new Date());
        almacen.guardar(ficheroRuta(usuarioId, id), r);
        i.actualizar(FichaRuta.de(r));
        i.setRutaActivaId(id);
        guardarIndice(i);
        return r;
    }

    @Nullable
    public synchronized Ruta duplicar(long rutaId, String sufijoCopia) {
        Ruta original = cargar(rutaId);
        if (original == null) return null;
        IndiceRutas i = indice();
        long id = idNuevo(i);
        Ruta copia = original.copiarCon(id, original.getNombre() + " " + sufijoCopia);
        copia.setIniciada(false);
        // Se duplica el recorrido, no lo ya entregado (contaría dos veces en la jornada)
        for (Parada p : copia.getParadas()) p.reiniciar();
        almacen.guardar(ficheroRuta(usuarioId, id), copia);
        i.actualizar(FichaRuta.de(copia));
        guardarIndice(i);
        return copia;
    }

    public synchronized void renombrar(long rutaId, String nombre) {
        Ruta r = cargar(rutaId);
        if (r == null) return;
        r.setNombre(nombre);
        guardar(r);
    }

    public synchronized void borrar(long rutaId) {
        borradas.add(rutaId);
        almacen.borrar(ficheroRuta(usuarioId, rutaId));
        IndiceRutas i = indice();
        i.quitar(rutaId);
        guardarIndice(i);
    }

    /**
     * La ruta con la que se abre la app: la activa, si no la primera, y si no hay ninguna se crea
     * una vacía con la ciudad del repartidor.
     */
    public synchronized Ruta cargarActivaOCrear(@Nullable Usuario u) {
        IndiceRutas i = indice();
        long activa = i.getRutaActivaId();
        if (activa > 0) {
            Ruta r = cargar(activa);
            if (r != null) return r;
        }
        for (FichaRuta f : i.getRutas()) {
            if (f.getId() == null) continue;
            Ruta r = cargar(f.getId());
            if (r != null) {
                setRutaActivaId(f.getId());
                return r;
            }
        }
        String ciudad = u == null || u.getCiudad() == null ? "" : u.getCiudad();
        return crear("Ruta 1", ciudad);
    }
}
