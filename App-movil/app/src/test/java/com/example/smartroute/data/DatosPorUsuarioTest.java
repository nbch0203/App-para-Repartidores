package com.example.smartroute.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.smartroute.models.FichaRuta;
import com.example.smartroute.models.IndiceRutas;
import com.example.smartroute.models.Parada;
import com.example.smartroute.models.Ruta;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.List;

/**
 * Datos separados por repartidor. Lo que se vigila aquí es que las rutas de un usuario no se vean
 * desde otro y que duplicar una ruta clone las paradas en vez de compartir los mismos objetos.
 */
public class DatosPorUsuarioTest {

    @Rule
    public TemporaryFolder carpeta = new TemporaryFolder();

    private AlmacenJson almacen;
    private RepositorioRutas deAna;
    private RepositorioRutas deLuis;

    @Before
    public void preparar() throws Exception {
        almacen = new AlmacenJson(carpeta.newFolder("files"));
        deAna = new RepositorioRutas(almacen, 1);
        deLuis = new RepositorioRutas(almacen, 2);
    }

    // ---------------------------------------------------------------- rutas de los ficheros

    @Test
    public void cadaUsuarioTieneSuCarpeta() {
        assertEquals("u1", RepositorioRutas.carpeta(1));
        assertEquals("u1/rutas.json", RepositorioRutas.ficheroIndice(1));
        assertEquals("u1/ruta_7.json", RepositorioRutas.ficheroRuta(1, 7));
        assertEquals("u2/ruta_7.json", RepositorioRutas.ficheroRuta(2, 7));
    }

    @Test
    public void lasRutasDeUnUsuarioNoAparecenEnOtro() {
        deAna.crear("Mañana", "Madrid");
        deAna.crear("Tarde", "Madrid");
        deLuis.crear("Reparto", "Sevilla");

        assertEquals(2, deAna.listar().size());
        assertEquals(1, deLuis.listar().size());
        assertEquals("Reparto", deLuis.listar().get(0).getNombre());
    }

    @Test
    public void laRutaSeGuardaYSeVuelveALeerConSusParadas() {
        Ruta r = deAna.crear("Mañana", "Madrid");
        r.getParadas().add(parada(1, "PKG-1"));
        r.getParadas().add(parada(2, "PKG-2"));
        deAna.guardar(r);

        Ruta leida = deAna.cargar(r.getId());

        assertNotNull(leida);
        assertEquals("Mañana", leida.getNombre());
        assertEquals(2, leida.getParadas().size());
        assertEquals("PKG-2", leida.getParadas().get(1).getCodigo());
    }

    @Test
    public void duplicarClonaLasParadasEnVezDeCompartirlas() {
        Ruta original = deAna.crear("Mañana", "Madrid");
        original.getParadas().add(parada(1, "PKG-1"));
        deAna.guardar(original);

        Ruta copia = deAna.duplicar(original.getId(), " (copia)");

        assertNotNull(copia);
        assertNotEquals(original.getId(), copia.getId());
        assertEquals(1, copia.getParadas().size());
        Parada pOriginal = deAna.cargar(original.getId()).getParadas().get(0);
        Parada pCopia = copia.getParadas().get(0);
        assertNotSame(pOriginal, pCopia);

        // Marcar entregada en la copia no puede tocar la original
        pCopia.marcarEntregado();
        deAna.guardar(copia);
        assertEquals(0, deAna.cargar(original.getId()).getEntregadas());
        assertEquals(1, deAna.cargar(copia.getId()).getEntregadas());
    }

    @Test
    public void borrarUnaRutaDejaLasDemasYMueveLaActiva() {
        Ruta a = deAna.crear("Mañana", "Madrid");
        Ruta bb = deAna.crear("Tarde", "Madrid");
        deAna.setRutaActivaId(bb.getId());

        deAna.borrar(bb.getId());

        assertEquals(1, deAna.listar().size());
        assertEquals(a.getId().longValue(), deAna.rutaActivaId());
        assertNull(deAna.cargar(bb.getId()));
    }

    @Test
    public void renombrarActualizaLaFichaDeLaLista() {
        Ruta r = deAna.crear("Mañana", "Madrid");

        deAna.renombrar(r.getId(), "Zona norte");

        assertEquals("Zona norte", deAna.cargar(r.getId()).getNombre());
        assertEquals("Zona norte", deAna.listar().get(0).getNombre());
    }

    /** Si el índice se corrompe o se borra, las rutas siguen en disco y hay que recuperarlas. */
    @Test
    public void elIndicePerdidoSeReconstruyeDesdeLosFicherosDeRuta() {
        Ruta a = deAna.crear("Mañana", "Madrid");
        deAna.crear("Tarde", "Madrid");
        assertTrue(almacen.borrar(RepositorioRutas.ficheroIndice(1)));
        assertFalse(almacen.existe(RepositorioRutas.ficheroIndice(1)));

        List<FichaRuta> rutas = new RepositorioRutas(almacen, 1).listar();

        assertEquals(2, rutas.size());
        assertNotNull(new RepositorioRutas(almacen, 1).cargar(a.getId()));
    }

    // ---------------------------------------------------------------- ids del índice

    @Test
    public void losIdsNoSeRepitenNiConUnIndiceVenidoDeFuera() {
        IndiceRutas i = new IndiceRutas();
        FichaRuta f = new FichaRuta();
        f.setId(50L);                 // el índice llega con un id más alto que el contador
        i.actualizar(f);

        assertEquals(51, i.nuevoId());
        assertEquals(52, i.nuevoId());
    }

    @Test
    public void actualizarReemplazaLaFichaDelMismoId() {
        IndiceRutas i = new IndiceRutas();
        i.actualizar(ficha(1, "Vieja"));
        i.actualizar(ficha(1, "Nueva"));

        assertEquals(1, i.getRutas().size());
        assertEquals("Nueva", i.getRutas().get(0).getNombre());
    }

    @Test
    public void quitarLaRutaActivaPasaLaActivaALaQueQueda() {
        IndiceRutas i = new IndiceRutas();
        i.actualizar(ficha(1, "A"));
        i.actualizar(ficha(2, "B"));
        i.setRutaActivaId(2);

        i.quitar(2);

        assertEquals(1, i.getRutaActivaId());
        assertNull(i.buscar(2));
        assertNotNull(i.buscar(1));
    }

    @Test
    public void quitarLaUltimaRutaDejaLaActivaEnCero() {
        IndiceRutas i = new IndiceRutas();
        i.actualizar(ficha(1, "A"));
        i.setRutaActivaId(1);

        i.quitar(1);

        assertEquals(0, i.getRutaActivaId());
        assertTrue(i.getRutas().isEmpty());
    }

    @Test
    public void laFichaResumeLaRutaSinCargarLasParadas() {
        Ruta r = new Ruta(9L, "Mañana", "", "Madrid", "", "", new java.util.Date());
        r.getParadas().add(parada(1, "PKG-1"));
        r.getParadas().add(parada(2, "PKG-2"));
        r.getParadas().get(0).marcarEntregado();
        r.setDistanciaTotalKm(12.5);

        FichaRuta f = FichaRuta.de(r);

        assertEquals(Long.valueOf(9), f.getId());
        assertEquals("Mañana", f.getNombre());
        assertEquals(2, f.getNumParadas());
        assertEquals(1, f.getEntregadas());
        assertEquals(12.5, f.getKm(), 0.001);
    }

    // ---------------------------------------------------------------- usuarios

    @Test
    public void crearUsuariosDaIdsDistintosYBorrarUnoSeLlevaSusRutas() {
        RepositorioUsuarios usuarios = new RepositorioUsuarios(almacen);
        long id1 = usuarios.crear("Ana", "Gil", "Madrid", "600111222").getId();
        long id2 = usuarios.crear("Luis", "Mora", "Sevilla", "600333444").getId();
        assertNotEquals(id1, id2);

        new RepositorioRutas(almacen, id2).crear("Reparto", "Sevilla");
        assertTrue(almacen.existe(RepositorioRutas.ficheroIndice(id2)));

        usuarios.borrar(id2);

        assertNull(usuarios.buscar(id2));
        assertNotNull(usuarios.buscar(id1));
        assertFalse(almacen.existe(RepositorioRutas.ficheroIndice(id2)));
    }

    @Test
    public void sembrarUsuariosDeMuestraSoloActuaUnaVez() {
        RepositorioUsuarios usuarios = new RepositorioUsuarios(almacen);
        usuarios.sembrarSiVacio();
        int tras = usuarios.listar().size();
        assertTrue(tras > 0);

        usuarios.sembrarSiVacio();

        assertEquals(tras, usuarios.listar().size());
    }

    /** Sin su perfil en usuarios.json, la carpeta sigue siendo de quien era. */
    @Test
    public void unUsuarioNuevoNoHeredaLaCarpetaDeUnPerfilPerdido() {
        deAna.crear("Mañana", "Madrid");      // carpeta u1 sin perfil

        assertEquals(Long.valueOf(2), new RepositorioUsuarios(almacen).crear("Eva", "", "", "").getId());
    }

    // ---------------------------------------------------------------- borrar y duplicar

    @Test
    public void elIdDeUnaRutaBorradaNoSeReutiliza() {
        // La ruta migrada entra con guardar(), sin pasar por el contador de ids
        deAna.guardar(new Ruta(1L, "Migrada", "", "Madrid", "", "", new java.util.Date()));

        deAna.borrar(1);

        assertEquals(Long.valueOf(2), deAna.crear("Ruta 1", "Madrid").getId());
    }

    @Test
    public void unaEscrituraTardiaNoRecreaLaRutaBorrada() {
        Ruta r = deAna.crear("Mañana", "Madrid");
        deAna.borrar(r.getId());

        deAna.guardar(FichaRuta.de(r), deAna.aJson(r));

        assertNull(deAna.cargar(r.getId()));
        assertTrue(deAna.listar().isEmpty());
    }

    @Test
    public void duplicarDejaLaCopiaSinEntregar() {
        Ruta original = deAna.crear("Mañana", "Madrid");
        original.getParadas().add(parada(1, "PKG-1"));
        original.getParadas().get(0).marcarEntregado();
        deAna.guardar(original);

        Ruta copia = deAna.duplicar(original.getId(), "(copia)");

        assertEquals(0, copia.getEntregadas());
        assertEquals(1, deAna.cargar(original.getId()).getEntregadas());
    }

    @Test
    public void unEstadoDesconocidoCuentaComoPendiente() {
        Parada p = parada(1, "PKG-1");
        p.setEstado(null);                    // lo que deja Gson con un valor de enum que no existe

        assertFalse(p.isCompletada());
    }

    // ---------------------------------------------------------------- ficheros

    @Test
    public void unJsonIlegibleSeApartaEnVezDePisarse() {
        almacen.escribir("usuarios.json", "[{\"id\":104,\"nombre\":\"Ana");

        new RepositorioUsuarios(almacen).sembrarSiVacio();

        assertTrue(almacen.existe("usuarios.json.corrupto"));
        assertTrue(almacen.existe("usuarios.json"));
    }

    @Test
    public void siFallaLaEscrituraQuedaLoAnterior() {
        almacen.guardar("dato.json", "José Muñoz");
        assertTrue(almacen.fichero("dato.json.tmp/x").getParentFile().isDirectory());   // estorba al temporal

        almacen.guardar("dato.json", "otro");

        assertEquals("José Muñoz", almacen.leer("dato.json", String.class));
    }

    // ---------------------------------------------------------------- utilidades

    private static Parada parada(long id, String codigo) {
        return new Parada(id, codigo, "Dest " + id, "Calle " + id, "Centro",
                40.4 + id / 100.0, -3.7, "09:00");
    }

    private static FichaRuta ficha(long id, String nombre) {
        FichaRuta f = new FichaRuta();
        f.setId(id);
        f.setNombre(nombre);
        return f;
    }

    @Test
    public void siNoSePuedeGuardarAvisaYConservaLoAnterior() {
        int[] avisos = {0};
        almacen.setAlFallarEscritura(() -> avisos[0]++);
        almacen.guardar("dato.json", "bueno");
        assertEquals(0, avisos[0]);

        // Una carpeta con el nombre del temporal impide escribirlo, como un disco lleno
        assertTrue(almacen.fichero("dato.json.tmp").mkdir());
        almacen.guardar("dato.json", "nuevo");

        assertEquals(1, avisos[0]);
        assertEquals("bueno", almacen.leer("dato.json", String.class));
    }
}
