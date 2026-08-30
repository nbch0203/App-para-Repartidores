package com.example.smartroute;

import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.example.smartroute.data.AlmacenJson;
import com.example.smartroute.data.MigracionUsuarios;
import com.example.smartroute.data.Preferencias;
import com.example.smartroute.data.RepositorioUsuarios;
import com.example.smartroute.data.RutaRepository;
import com.example.smartroute.data.Sesion;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;

import java.io.File;

/** Application: aplica el modo oscuro guardado y mantiene el repositorio único de la ruta. */
public class SmartRouteApp extends Application {

    private RutaRepository repositorio;
    private Preferencias preferencias;
    private AlmacenJson almacen;
    private Sesion sesion;
    private RepositorioUsuarios usuarios;

    @Override
    public void onCreate() {
        super.onCreate();
        preferencias = new Preferencias(this);
        preferencias.aplicarTema();
        almacen = new AlmacenJson(this);
        avisarSiNoSeGuarda();
        sesion = new Sesion(this);
        usuarios = new RepositorioUsuarios(almacen);
        MigracionUsuarios.ejecutarSiHaceFalta(this, almacen, usuarios, sesion,
                getSharedPreferences("smartroute_prefs", MODE_PRIVATE));
        configurarOsmdroid();
    }

    /** Cada cambio escribe varios ficheros seguidos: la espera los junta en un solo aviso. */
    private void avisarSiNoSeGuarda() {
        Handler principal = new Handler(Looper.getMainLooper());
        Runnable aviso = () -> Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show();
        almacen.setAlFallarEscritura(() -> {
            principal.removeCallbacks(aviso);
            principal.postDelayed(aviso, 500);
        });
    }

    /**
     * osmdroid exige un User-Agent identificable y una carpeta de caché de tiles (sin permisos extra).
     * OpenStreetMap bloquea los User-Agent genéricos (p. ej. "com.example.*"), así que se usa
     * el nombre de la app + versión, como pide su política de uso de tiles.
     */
    private void configurarOsmdroid() {
        IConfigurationProvider cfg = Configuration.getInstance();
        cfg.setUserAgentValue(getUserAgent());
        File base = new File(getCacheDir(), "osmdroid");
        purgarCacheSiCambiaVersion(base);
        cfg.setOsmdroidBasePath(base);
        cfg.setOsmdroidTileCache(new File(base, "tiles"));
        cfg.setTileFileSystemCacheMaxBytes(80L * 1024 * 1024);
        cfg.setTileFileSystemCacheTrimBytes(60L * 1024 * 1024);
    }

    /** Al actualizar la app se vacía la caché de tiles (evita conservar tiles erróneos o de otro proveedor). */
    private void purgarCacheSiCambiaVersion(File base) {
        android.content.SharedPreferences sp = getSharedPreferences("osmdroid_cache", MODE_PRIVATE);
        String clave = versionApp() + "/osm-mapnik";
        if (!clave.equals(sp.getString("generacion", null))) {
            borrarRecursivo(base);
            sp.edit().putString("generacion", clave).apply();
        }
    }

    private static void borrarRecursivo(File f) {
        if (f == null || !f.exists()) return;
        File[] hijos = f.listFiles();
        if (hijos != null) for (File h : hijos) borrarRecursivo(h);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private String versionApp() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "1.0";
        }
    }

    public AlmacenJson getAlmacen() {
        return almacen;
    }

    public Sesion getSesion() {
        return sesion;
    }

    public RepositorioUsuarios getUsuarios() {
        return usuarios;
    }

    /** Hay sesión solo si el id guardado corresponde a un perfil que sigue existiendo. */
    public boolean haySesion() {
        return sesion.haySesion() && usuarios.buscar(sesion.usuarioId()) != null;
    }

    public synchronized RutaRepository getRepositorio() {
        if (repositorio == null) {
            repositorio = new RutaRepository(almacen, usuarios, sesion.usuarioId(), getUserAgent());
        }
        return repositorio;
    }

    /**
     * Cambia de repartidor. Quien llame debe relanzar MainActivity con CLEAR_TASK: si no, los
     * fragments seguirían observando el repositorio del usuario anterior.
     */
    public synchronized void cambiarUsuario(long usuarioId) {
        cerrarRepositorio();
        sesion.entrar(usuarioId);
    }

    public synchronized void cerrarSesion() {
        cerrarRepositorio();
        sesion.salir();
    }

    private void cerrarRepositorio() {
        if (repositorio != null) repositorio.cerrar();
        repositorio = null;
    }

    /** Identifica la app ante OpenStreetMap (tiles y enrutador), como exige su política de uso. */
    public String getUserAgent() {
        return "SmartRoute/" + versionApp() + " (Android; app personal de reparto)";
    }

    public Preferencias getPreferencias() {
        return preferencias;
    }
}
