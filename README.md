# SmartRoute · App para Repartidores

App Android para organizar el reparto del día: ordena las paradas, guía al repartidor hasta cada una y registra las entregas y las incidencias.

> Proyecto personal en desarrollo. El código de la app está en la rama `Desarrollo`.

## Funcionalidades

- **Rutas:** crear y gestionar varias rutas por repartidor.
- **Optimización:** calcula un buen orden de paradas según el tiempo por carretera, con reordenación manual y opción de reoptimizar en cada parada.
- **Mapa:** paradas, trazado de la ruta y posición en tiempo real.
- **Navegación:** abre la siguiente parada en Google Maps o Waze con un toque.
- **Entregas e incidencias:** marca cada parada como entregada o no entregada, con su motivo (ausente, dirección incorrecta, paquete dañado…).
- **Escáner de etiquetas:** lee códigos y texto con la cámara para añadir paradas.
- **Contacto:** llamada o WhatsApp al destinatario.
- **Resumen:** estadísticas de la jornada, gráfica semanal e informe por correo.
- **Perfiles:** varios repartidores en el mismo móvil, cada uno con sus datos.
- **Tema claro y oscuro.**

## Tecnologías

| Área | Tecnología |
|---|---|
| Lenguaje | Java 11 |
| Plataforma | Android 8.0 o superior (`minSdk` 26, `targetSdk` 36) |
| Interfaz | XML Views, ViewBinding, Material 3 |
| Arquitectura | ViewModel, LiveData, Navigation |
| Mapa | osmdroid con OpenStreetMap |
| Rutas | OSRM (servidores públicos) y optimizador propio |
| Ubicación | Google Play Services Location |
| Escáner | CameraX y ML Kit |
| Datos | JSON local con Gson |
| Compilación y tests | Gradle 9.1, JUnit 4, GitHub Actions |

No necesita claves de API.

## Arquitectura

```mermaid
flowchart TD
    UI["<b>ui</b><br/>Pantallas: sesión, ruta, rutas, perfil, resumen"]
    VM["<b>viewmodel</b><br/>RutaViewModel"]
    DATA["<b>data</b><br/>Repositorios, historial y preferencias"]
    GPS["<b>service</b><br/>Seguimiento GPS"]
    UTIL["<b>util</b><br/>Optimización, navegación y escáner"]
    JSON[("JSON local")]
    OSRM["OSRM<br/>tiempos y trazado"]
    NAV["Google Maps / Waze"]

    UI <--> VM
    VM <--> DATA
    GPS -- ubicación --> VM
    DATA <--> JSON
    DATA --> UTIL
    UI --> UTIL
    UTIL <--> OSRM
    UTIL --> NAV
```

El diseño de las pantallas se puede probar abriendo [diseno/index.html](diseno/index.html) en el navegador.

Las clases de datos comunes (`Ruta`, `Parada`, `Incidencia`…) están en `models`. Las decisiones técnicas se explican en [PLAN.md](PLAN.md).

## Instalación

### En el móvil

1. Descarga `SmartRoute.apk` desde [Releases](https://github.com/nbch0203/App-para-Repartidores/releases/latest).
2. Ábrelo y permite instalar aplicaciones de ese origen cuando Android lo pida.

Funciona en móviles con Android 8.0 o superior y procesador ARM (32 o 64 bits).

### Desde el código

**Requisitos:** JDK 17, Android SDK 36.1 y un móvil o emulador con Android 8.0 o superior. El móvil debe tener activada la depuración USB.

1. Clona la rama `Desarrollo`:

   ```bash
   git clone -b Desarrollo https://github.com/nbch0203/App-para-Repartidores.git
   ```

2. Abre la carpeta `App-para-Repartidores/App-movil` en Android Studio y espera a que sincronice Gradle.
3. Elige el dispositivo y pulsa **Run**.

#### Desde la terminal

Indica antes dónde está el SDK con la variable `ANDROID_HOME` o con `sdk.dir` en `App-movil/local.properties`.

```bash
cd App-para-Repartidores/App-movil
./gradlew installDebug          # compila e instala en el dispositivo conectado
./gradlew testDebugUnitTest     # ejecuta los tests
```

En Windows usa `.\gradlew.bat` en lugar de `./gradlew`.

### Publicar un APK

GitHub Actions pasa los tests, genera el APK y lo publica en [Releases](https://github.com/nbch0203/App-para-Repartidores/releases) con cada push a `main` o `Desarrollo` que cambie la app. Si un test falla, no se publica nada. Los cambios solo de documentación no generan versión.

## Limitaciones

- El orden de las paradas se calcula sin tráfico en directo; el tráfico lo aportan Google Maps o Waze al navegar.
- El mapa y el cálculo por carretera necesitan conexión. Sin ella, las paradas se pueden ordenar por cercanía.

## Créditos

Mapa © colaboradores de [OpenStreetMap](https://www.openstreetmap.org/copyright). Rutas con [OSRM](https://project-osrm.org/). Fuente [Inter](App-movil/LICENSE-Inter-OFL.txt), con licencia OFL.
