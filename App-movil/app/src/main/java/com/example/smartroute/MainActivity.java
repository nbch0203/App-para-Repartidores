package com.example.smartroute;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import android.content.Intent;

import com.example.smartroute.databinding.ActivityMainBinding;
import com.example.smartroute.ui.sesion.SesionActivity;

/** Contenedor único: barra inferior Ruta / Perfil + NavHostFragment (ver res/navigation/nav_graph.xml). */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Sin sesión no se infla nada: así nadie crea el ViewModel con un repartidor inexistente
        if (!((SmartRouteApp) getApplication()).haySesion()) {
            startActivity(new Intent(this, SesionActivity.class));
            finish();
            return;
        }
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Edge-to-edge (obligatorio con targetSdk 35+): el contenido baja del status bar,
        // la barra inferior ya gestiona el inset del navigation bar.
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            v.setPadding(0, bars.top, 0, 0);
            return insets;
        });

        NavHostFragment host = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host);
        if (host != null) {
            NavController nav = host.getNavController();
            NavigationUI.setupWithNavController(binding.bottomNav, nav);
            // Volver a pulsar la pestaña activa regresa al inicio de esa sección (p. ej. Resumen → Perfil)
            binding.bottomNav.setOnItemReselectedListener(item ->
                    nav.popBackStack(item.getItemId(), false));
        }
    }
}
