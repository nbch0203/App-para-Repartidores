package com.example.smartroute.models;

import androidx.annotation.Nullable;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Índice de las rutas de un repartidor: cuál está activa, el último id usado y una ficha por ruta.
 * Toda la lógica de ids vive aquí para poder probarla sin Android.
 */
public class IndiceRutas implements Serializable {

    private long rutaActivaId;
    private long ultimoId;
    private ArrayList<FichaRuta> rutas = new ArrayList<>();

    public List<FichaRuta> getRutas() {
        if (rutas == null) rutas = new ArrayList<>();
        return rutas;
    }

    public long getRutaActivaId() {
        return rutaActivaId;
    }

    public void setRutaActivaId(long rutaActivaId) {
        this.rutaActivaId = rutaActivaId;
    }

    /** Siguiente id libre: nunca repite, ni siquiera si el índice venía con ids más altos. */
    public long nuevoId() {
        long max = ultimoId;
        for (FichaRuta f : getRutas()) {
            if (f.getId() != null && f.getId() > max) max = f.getId();
        }
        ultimoId = max + 1;
        return ultimoId;
    }

    /** Inserta la ficha o reemplaza la que tenga su mismo id. */
    public void actualizar(FichaRuta ficha) {
        if (ficha == null || ficha.getId() == null) return;
        ultimoId = Math.max(ultimoId, ficha.getId());
        List<FichaRuta> fs = getRutas();
        for (int i = 0; i < fs.size(); i++) {
            Long id = fs.get(i).getId();
            if (id != null && id.equals(ficha.getId())) {
                fs.set(i, ficha);
                return;
            }
        }
        fs.add(ficha);
    }

    /** Quita la ruta; si era la activa, pasa a serlo la primera que quede (0 si no queda ninguna). */
    public void quitar(long rutaId) {
        ultimoId = Math.max(ultimoId, rutaId);   // el id de una ruta borrada no se reutiliza
        List<FichaRuta> fs = getRutas();
        for (int i = 0; i < fs.size(); i++) {
            Long id = fs.get(i).getId();
            if (id != null && id == rutaId) {
                fs.remove(i);
                break;
            }
        }
        if (rutaActivaId == rutaId) {
            rutaActivaId = fs.isEmpty() || fs.get(0).getId() == null ? 0 : fs.get(0).getId();
        }
    }

    @Nullable
    public FichaRuta buscar(long rutaId) {
        for (FichaRuta f : getRutas()) {
            if (f.getId() != null && f.getId() == rutaId) return f;
        }
        return null;
    }
}
