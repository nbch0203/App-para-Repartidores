package com.example.smartroute.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;

import com.example.smartroute.data.RutaRepository.ResultadoOrden;
import com.example.smartroute.models.FichaRuta;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Cambios de ruta en el repositorio: qué se guarda, qué ve la lista y qué pasa con lo que quedó a medias. */
public class RutaRepositoryTest {

    @Rule
    public TemporaryFolder carpeta = new TemporaryFolder();

    private AlmacenJson almacen;
    private RutaRepository repo;

    @Before
    public void preparar() throws Exception {
        // Las peticiones a OSRM se estrellan contra un puerto local cerrado: el test no sale a la red
        System.setProperty("https.proxyHost", "127.0.0.1");
        System.setProperty("https.proxyPort", "9");
        // LiveData sin hilo principal de Android: todo se ejecuta en el momento
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override
            public void executeOnDiskIO(Runnable r) {
                r.run();
            }

            @Override
            public void postToMainThread(Runnable r) {
                r.run();
            }

            @Override
            public boolean isMainThread() {
                return true;
            }
        });
        almacen = new AlmacenJson(carpeta.newFolder("files"));
        repo = new RutaRepository(almacen, new RepositorioUsuarios(almacen), 1, "test");
    }

    @After
    public void limpiar() {
        repo.cerrar();
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test
    public void renombrarLaActivaSeVeEnLaLista() {
        repo.renombrarRuta(repo.rutaActivaId(), "Zona norte");
        repo.cerrar();   // espera a las escrituras pendientes

        List<FichaRuta> fichas = repo.getRutas().getValue();
        assertEquals(1, fichas.size());
        assertEquals("Zona norte", fichas.get(0).getNombre());
    }

    @Test
    public void restaurarLaDemoNoTocaLaRutaAbierta() {
        long mia = repo.rutaActivaId();
        repo.anadirParada("Ana", "Calle Real 1", "", null, null);

        repo.restaurarDemo();

        assertNotEquals(mia, repo.rutaActivaId());
        assertEquals(8, repo.rutaActual().getTotal());
        assertTrue(repo.abrirRuta(mia));
        assertEquals("Calle Real 1", repo.rutaActual().getParadas().get(0).getDireccion());
    }

    @Test
    public void abrirUnaRutaIlegibleDejaAbiertaLaActual() {
        long mia = repo.rutaActivaId();
        almacen.escribir(RepositorioRutas.ficheroRuta(1, 50), "{\"id\":50,");

        assertFalse(repo.abrirRuta(50));

        assertEquals(mia, repo.rutaActivaId());
    }

    @Test
    public void cambiarDeRutaCancelaLaOptimizacionYAvisaUnaVez() {
        repo.anadirParada("Ana", "A", "", 40.41, -3.70);
        repo.anadirParada("Luis", "B", "", 40.42, -3.71);
        List<ResultadoOrden> avisos = new ArrayList<>();
        repo.optimizarPorCarretera(null, false, avisos::add);
        assertTrue(avisos.isEmpty());

        repo.crearRuta("Tarde", "Madrid");

        assertEquals(Arrays.asList(ResultadoOrden.CANCELADO), avisos);
        assertEquals(0, repo.rutaActual().getTotal());
        assertFalse(repo.rutaActual().isIniciada());
    }

    @Test
    public void lasEntregasDeHoySobrevivenACambiarYBorrarRutas() {
        long mia = repo.rutaActivaId();
        long parada = repo.anadirParada("Ana", "A", "", null, null).getId();
        repo.marcarEntregado(parada);
        assertEquals(1, repo.getHistorial().entregasHoy());   // sin esperar al disco

        repo.borrarRuta(mia);

        assertNotEquals(mia, repo.rutaActivaId());
        assertEquals(1, repo.getHistorial().entregasHoy());
    }
}
