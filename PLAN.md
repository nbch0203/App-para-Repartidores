# Plan de implementación — SmartRoute (App para Repartidores)



Los commits se hacen solo cuando el usuario los pide: uno por cambio grande, con prefijo (Add, Fix, Docs, CI…).

Objetivo: llevar la interfaz del prototipo de diseño
a la app Android nativa de `App-movil/` (Java + XML + Material 3).

Fecha del plan: 2026-09-19. Última actualización: 2026-12-24 (estado actual en §16).

---

## 1. Decisiones de base

| Tema             | Decisión                                                                                       | Por qué                                                                                                                                                                                                                                        |
| ---------------- | ----------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Stack UI         | **Java + XML Views + Material Components 3** (lo que ya había)                           | Migrar a Kotlin/Compose sería reescribir el proyecto; el diseño mapea directo a`BottomSheetBehavior`, `RecyclerView`, `ChipGroup`, `BottomNavigationView`, `MaterialSwitch`.                                                        |
| Mapa | **osmdroid + tiles de OpenStreetMap** (sin API key) | Cambiado el 2026-09-19: Google Maps exigía clave y cuenta de Google Cloud; CARTO también pasó a exigir clave. OSM sirve tiles gratis si el User-Agent identifica la app (`SmartRoute/1.0 (Android; …)`; los `com.example.*` genéricos se bloquean). En modo oscuro se aplica un filtro de color a los tiles. |
| Arquitectura     | 1 Activity + Fragments +**Navigation Component**, `ViewModel` + `LiveData` compartido | `RutaViewModel` es el equivalente al `useState` del root de React.                                                                                                                                                                          |
| Persistencia     | **Gson → JSON en `filesDir`** vía `AlmacenJson`                                     | Suficiente para 8-30 paradas/ruta; Room queda como mejora futura.                                                                                                                                                                               |
| Gráfica semanal | `View` personalizada con `Canvas`                                                           | Evita depender de MPAndroidChart (sin mantener, requiere JitPack).                                                                                                                                                                              |
| Geocodificación | `android.location.Geocoder`                                                                   | Gratis, sin key; sirve para "Añadir parada" / "Cambiar dirección".                                                                                                                                                                            |

### Notas del mapa (osmdroid)

- Configuración en `SmartRouteApp.configurarOsmdroid()`: User-Agent, caché de tiles en `cacheDir/osmdroid`
  (se purga al cambiar la versión de la app) y límite de 80 MB.
- Política de tiles de OSM: uso ligero y User-Agent identificable. Para producción con muchos usuarios
  habría que pasar a un proveedor con clave (MapTiler, Stadia, Thunderforest…) cambiando solo `setTileSource`.
- Modo oscuro: `RutaFragment.filtroTiles(true)` invierte y desatura los tiles (equivale al mapa DARK del prototipo).

---

## 2. Mapeo diseño → Android

| Diseño (React)              | Android                                                                                                               |
| ---------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| `LIGHT` / `DARK` Theme   | `values/colors.xml` + `values-night/colors.xml`, tema Material3 con `colorPrimary=#1967D2` (oscuro `#4A8FE8`) |
| `STOP_COLORS` (8 colores)  | `colors.xml` + array `stop_colors`                                                                                |
| `Stop`                     | `models.Parada`                                                                                                     |
| `IncidentType` (6 valores) | `models.TipoIncidencia`                                                                                             |
| `BottomNav` Ruta/Perfil    | `BottomNavigationView` + `nav_graph.xml`                                                                          |
| `RutaScreen` mapa + sheet | `RutaFragment`: `CoordinatorLayout` → `org.osmdroid.views.MapView` + sheet con `BottomSheetBehavior` |
| `StopRow`                  | `ParadaAdapter` + `item_parada.xml`                                                                               |
| `StopActionPopup`          | `AccionParadaBottomSheet`                                                                                           |
| `IncidentModal`            | `IncidenciaBottomSheet`                                                                                             |
| `EditStopScreen`           | `EditarParadaFragment` (slide-up)                                                                                   |
| `PerfilScreen`             | `PerfilFragment`                                                                                                    |
| `ResumenScreen`            | `ResumenFragment` + `GraficaSemanalView`                                                                          |
| Animaciones Motion           | `anim/*.xml` en las acciones del nav_graph                                                                          |
| Inter (Google Fonts)         | `res/font/inter_*.ttf` (licencia OFL)                                                                               |
| Iconos lucide                | `res/drawable/ic_*.xml` (vectores con trazo)                                                                        |

## 3. Estructura de paquetes

```
com.example.smartroute/
├── SmartRouteApp, MainActivity
├── models/        Parada, EstadoParada, TipoIncidencia, Ruta, RutaCalculada, FichaRuta, IndiceRutas,
│                  Usuario, Reporte, DiaHistorico, DatosEtiqueta
├── data/          RutaRepository, RepositorioRutas, RepositorioUsuarios, AlmacenJson, Historial, Sesion,
│                  Preferencias, DatosSemilla, MigracionUsuarios, Serializacion (solo lee el formato antiguo)
├── viewmodel/     RutaViewModel
├── ui/ruta/       RutaFragment, ParadaAdapter, AccionParadaBottomSheet, IncidenciaBottomSheet,
│                  EditarParadaFragment, AnadirParadaDialog, EscanerFragment
├── ui/rutas/      RutasFragment, RutaAdapter
├── ui/perfil/     PerfilFragment
├── ui/resumen/    ResumenFragment, GraficaSemanalView
├── ui/sesion/     SesionActivity, UsuarioAdapter
├── service/       GpsTrackingService, UbicacionLiveData, Simulador
└── util/          EnrutadorOsrm, OrdenOptimo, OptimizadorRuta, Navegador, NavegacionExterna, GeocoderUtils,
                   EtiquetaParser, UbicacionPuntual, Contacto, MarcadorUtils, DistanciaUtils, Formatos
```

---

## 4. Fases

### Fase 0 — Sanear repo y proyecto  ✅

- [X] `.gitignore`: `gradle/` → `.gradle/`; dejar de ignorar `gradlew*` y `gradle/wrapper`.
- [X] `gradle/wrapper/gradle-wrapper.properties` creado y `gradle-wrapper.jar` versionado.
- [X] Corregir bugs: setters de `Ruta`, campos `static` de `Usuario`, servicio GPS sin `startForeground`.
- [X] Catálogo de dependencias: osmdroid, lifecycle-viewmodel/livedata, navigation, recyclerview, gson.
- [X] Manifest: permisos de foreground service / notificaciones / red.
- [X] Repo anidado: unificado el 24/12/2026 en un único repositorio en la carpeta raíz.
- [X] En este PC: JDK 17, SDK de Android y `local.properties` ajustados.

### Fase 1 — Sistema de diseño  ✅

Colores light/dark, tema Material3, fuente Inter, dimensiones, formas, iconos vectoriales, animaciones.

### Fase 2 — Modelo de datos, persistencia y ViewModel  ✅

`Parada` ampliada (código, destinatario, dirección, zona, hora, paquetes, orden, tipo, código puerta, nota,
tiempo en parada, incidencia), `Ruta` corregida, `Reporte` genera el informe de texto, `Serializacion` con Gson,
`RutaRepository` + `RutaViewModel`, datos semilla = las 8 paradas del prototipo con coordenadas de Madrid.

### Fase 3 — Shell de navegación  ✅

`MainActivity` + `BottomNavigationView` (Ruta / Perfil) + `nav_graph.xml`.

### Fase 4 — Pantalla Ruta  ✅

Mapa a pantalla completa, marcadores numerados con la paleta, polilínea, bottom sheet con búsqueda,
meta de ruta, acciones, banner de ruta activa, lista de paradas y barra inferior con 2 estados.

### Fase 5 — Interacciones de parada  ✅

Editar parada (pantalla completa), popup Entregado / No entregado, selector de tipo de incidencia, reiniciar parada.

### Fase 6 — Perfil y Resumen  ✅

Tarjeta de perfil con estadísticas reales, tema Automático / Claro / Oscuro, resumen con tasa de éxito, tiles,
gráfica semanal, lista de incidencias, descargar informe (.txt) y enviar por correo.

### Fase 7 — GPS y navegación real  ✅

Servicio en primer plano con notificación, posición propia en el mapa, "Siguiente parada" abre Google Maps
o Waze en modo navegación, distancia/ETA calculadas, compartir ruta como texto.

### Fase 8 — Añadir / buscar paradas  ✅

Búsqueda filtra la lista; menú ⋮ → añadir parada (Geocoder), ordenar por carretera o por cercanía sin red,
crear ruta de ejemplo; duplicar parada; cambiar dirección.

### Fase 9 — Pulido y release  ◐

- [X] Textos en `strings.xml`, `contentDescription`, animaciones de transición.
- [X] Tests unitarios de `Reporte`, `DistanciaUtils` y `Ruta`.
- [X] Reglas ProGuard para Gson (`proguard-rules.pro`).
- [x] Probado en Redmi Note 13 (mapa OSM, modo oscuro automático). Pendiente probar GPS en ruta real y exportar informe.
- [X] Icono de la app propio (24/12/2026).
- [ ] `minifyEnabled` en release.

## 5. Fuera del alcance v1

Tráfico y radares dentro del mapa propio (los dan Google Maps o Waze al navegar), "Cargar vehículo", "Ajustar",
notificaciones push, compartir en tiempo real con backend, pantallas de Notificaciones / Soporte.

---

## 6. Cómo compilar

**Android Studio (recomendado):** abrir la carpeta `App-movil/`, dejar que sincronice
`Run ▶`. Requiere JDK 17 (lo trae Android Studio) y
la plataforma **Android 36.1** (`compileSdk 36`, `minorApiLevel 1`), que el SDK Manager descarga solo.

**Línea de comandos:**

```
cd App-movil
# local.properties → sdk.dir=<ruta a tu Android SDK>
gradlew :app:assembleDebug          # APK en app/build/outputs/apk/debug/
gradlew :app:testDebugUnitTest      # tests unitarios
```

`local.properties` NO se versiona: cada máquina pone su `sdk.dir`. En Windows usa barras `/`
(`C:/Users/…/Sdk`) o dobles `\`.

## 7. Qué se hizo el 2026-09-19

- Prototipo de diseño portado íntegro a Android nativo (Java + XML + Material 3).
- 32 clases Java, 17 layouts, 43 iconos vectoriales, tema claro/oscuro, fuente Inter.
- Servicio GPS reescrito como foreground service correcto (antes crasheaba a los 5 s).
- Bugs previos corregidos: setters de `Ruta`, `Usuario` estático, `libs.versions.toml` fuera de git.
- Verificado con una toolchain temporal (JDK 17 + Gradle 9.1 + SDK 36.1) en el scratchpad de la sesión.

## 8. Correcciones del 2026-09-19 (tarde)

- Modo oscuro: por defecto sigue al sistema (antes forzaba claro); el interruptor muestra el modo real y
  mantener pulsada la fila vuelve a "automático" (`Preferencias`, tri-estado).
- Buscador: sin coincidencias, el mensaje de la lista y el botón Buscar del teclado abren "Añadir parada"
  con la dirección prerrellenada; al añadir se limpia la búsqueda.
- Mapa: Google Maps → osmdroid/OpenStreetMap (ver §1). Purga de caché de tiles por versión.

## 9. Navegación guiada (2026-09-19, noche)

Pantalla "Navega" del prototipo, sin API key:
- **Enrutador OSRM** (`util/EnrutadorOsrm`, servidores `routing.openstreetmap.de` y `router.project-osrm.org`):
  ruta por carretera con maniobras. El repositorio la pide cuando cambian las paradas (firma) y usa sus
  tramos para km y horas de llegada; si no hay red, vuelve a la estimación en línea recta.
- **`util/Navegador`**: proyecta la posición en la ruta, elige la siguiente maniobra, distancia/tiempo a la
  próxima parada, llegada (35 m) y desvío (60 m → recalcular desde la posición actual, máx. cada 20 s).
- **UI** (`RutaFragment`): al iniciar la ruta el sheet baja al 40 %, el mapa sigue la posición con rumbo
  arriba (zoom 17), tarjeta oscura con icono de giro + distancia + calle (+ "Después: …"), banner
  "Siguiente: 0.49 km · 12 min · llega 09:41". Tocar el mapa deja de seguir (botón para volver a centrar;
  mantenerlo pulsado alterna rumbo/norte arriba). Al llegar, la tarjeta dice "Has llegado" y al tocarla
  abre Entregado / No entregado. "Siguiente parada" abre Google Maps o Waze (se elige en Perfil) y, al llegar, pasa a "Marcar entrega" (24/12/2026).
- Pendiente de probar en la calle con GPS real (el sentido de rotación del mapa y de la flecha se han
  razonado, no verificado).

## 10. Correcciones y mejoras del 2026-09-25

**Correcciones**
- *Tema*: el interruptor binario dejaba la app fijada en claro/oscuro sin forma evidente de volver a
  seguir al sistema (en el móvil quedó `modo_oscuro_v2=0`, claro forzado, con el sistema en oscuro).
  Ahora es un selector **Automático / Claro / Oscuro** (`Preferencias.Tema`), y el valor antiguo se
  descarta al actualizar, de modo que todo el mundo vuelve a "Automático".
- *Botón centrar en mí*: antes solo aparecía navegando y con el seguimiento desactivado. Ahora está
  siempre visible (como Google Maps), cambia de icono cuando el mapa sigue la posición y, si aún no
  hay posición conocida, pide permiso y una lectura puntual (`util/UbicacionPuntual`).
- *Direcciones mal geocodificadas*: "calle de los pescadores 10" se resolvió en Barcelona y dejó la
  ruta en 1265 km. Ahora la búsqueda se sesga a la zona de reparto, se eligen entre varias
  coincidencias (con los km a la ruta a la vista) y se pide confirmación si la parada cae a más de
  80 km. Las paradas anómalas se marcan en la lista con "Lejos de la ruta" (mediana de coordenadas,
  robusta frente a un único punto disparatado).

**Mejoras pensadas para un repartidor autónomo**
- **Eliminar parada** (faltaba: una parada añadida por error no se podía quitar).
- **Llamar / WhatsApp al destinatario** desde la parada y desde el popup de entrega; teléfono editable.
- **Copiar dirección** manteniéndola pulsada.
- **Ganancias del día**: tarifa por entrega configurable en Perfil → "10,20 € · 12 entregas × 0,85 €"
  en Perfil y en el Resumen.
- **Historial real de jornadas** (`data/Historial`, `historial.json`): la gráfica semanal y las
  estadísticas del perfil dejan de usar datos inventados.
- **Pantalla siempre encendida** durante la ruta (ajuste en Perfil).

## 11. Panel de paradas e incidencias rápidas (2026-09-25)

**Bugs del panel desplegable de paradas**
- *La barra de acciones quedaba fuera de la pantalla*: el panel mide `match_parent` y al expandirse baja
  `expandedOffset` (100 dp), así que sus últimos 100 dp — donde están "Iniciar ruta" / "Siguiente parada" —
  caían por debajo del borde visible. Se reserva ese hueco con `paddingBottom` en el propio panel.
  Comprobado con `uiautomator dump` en el Redmi: panel [0,891]-[1080,2014], reserva 275 px = 100 dp.
- *No se podía llegar al final de la lista con el panel contraído*: la lista se extiende por debajo de la
  zona visible. Ahora recibe un `paddingBottom` dinámico igual a la parte oculta (`ajustarPaddingLista`).
- *Rebote al arrastrar*: el estado intermedio (`HALF_EXPANDED`) volvía siempre a contraído, de modo que un
  arrastre hacia arriba podía caerse otra vez. Ahora se completa el gesto en la dirección en la que iba.
- *Barra invisible pero pulsable*: estaba con `alpha = 0`, así que seguía recibiendo toques (se podía
  iniciar la ruta sin querer tocando el mapa sobre esa franja). Ahora se oculta con `INVISIBLE`.
- Al enfocar el buscador el panel se expande solo, para que el teclado no tape la lista.

**Incidencias en un toque**
El popup de la parada (Entregado / No entregado) incluye ahora un chip por tipo de incidencia
(Ausente, Dir. incorrecta, Dañado, Rechazado, Sin acceso, Otro): un toque la registra sin pasar por la
pantalla intermedia, que sigue disponible desde "No entregado".

## 12. Escaneo de etiquetas con la cámara (2026-09-26)

Añadir una parada ya no obliga a teclear ni a dictar la dirección: el botón de escaneo de la barra de
búsqueda (y el menú ⋮ → "Escanear etiqueta") abre la cámara y lee la etiqueta del paquete.

- **Qué lee**: a la vez los códigos (QR, Code128/39/93, DataMatrix, PDF417, EAN-13, ITF, Aztec) y el
  **texto impreso** por OCR. Los datos se acumulan entre fotogramas: el código puede leerse en uno y la
  dirección en otro.
- **Tecnología**: CameraX + ML Kit con los modelos **embebidos en la app** (`barcode-scanning`,
  `text-recognition`): sin API key, sin cuenta y sin conexión.
- **`util/EtiquetaParser`** (lógica pura, 9 tests): del QR entiende JSON y pares `clave=valor`
  (dirección, cp, ciudad, nombre, teléfono, tracking); del texto extrae tipo de vía (incluye catalán,
  gallego y euskera), código postal español válido (01xxx–52xxx), teléfono, nº de envío y destinatario,
  **ignorando el bloque del remitente**. Convierte el MAYÚSCULAS de las etiquetas a "Calle Mayor 12, 3ºA".
- El resultado abre "Añadir parada" ya relleno (dirección, destinatario, teléfono y nº de envío como
  código de la parada), y sigue pasando por la confirmación de dirección y el aviso de "lejos de la ruta".
- **Tamaño**: los modelos suben el APK de 11 MB a 38 MB (se limitan las librerías nativas a
  arm64-v8a/armeabi-v7a). Si algún día molesta, la variante `play-services-mlkit-*` descarga los modelos
  bajo demanda y deja el APK pequeño, a cambio de depender de Play Services.

## 13. Revisión general e interfaz (2026-10-03)

**Descuadres corregidos** (auditoría automática de los 20 layouts, `scratchpad/audit_layouts.py`):
- `row_campo_edicion` (Editar parada): la etiqueta tenía `minWidth=120dp` y el valor no se recortaba, así
  que "Localizador · Grande, Bolso, Del.Der." se partía y descuadraba la fila. Ahora reparten 4/5 con
  `ellipsize`.
- **Alturas fijas** en botones (44/46 dp) que cortaban el texto con la fuente del sistema grande: pasan a
  `wrap_content` + `minHeight` en la barra de ruta, el popup de entrega, editar parada y el escáner.
- `maxLines` + `ellipsize` en los textos que podían empujar a sus vecinos: meta de ruta, ciudad, banner de
  navegación, hora y zona de cada parada, filas del perfil, tiles del resumen, chips de incidencia,
  dirección del popup y panel del escáner.

**Bugs encontrados al revisar el código**
- El historial de jornadas se escribía en disco **en el hilo principal** cada vez que se marcaba una
  entrega; ahora va al executor de E/S.
- El escáner se quedaba con la **primera** lectura de cada campo: si el OCR leía media dirección, ya no se
  corregía. Ahora gana la lectura más completa.
- El escáner podía usar los lectores de ML Kit después de cerrarlos al salir de la pantalla.
- Limpieza: 15 strings, 2 iconos, 1 color y 1 array que habían quedado sin uso.

**Escaneo verificado (tests `EscaneoAParadaTest`, 5 casos)**
Se comprueba la cadena entera —etiqueta → datos → parada— con los cuatro campos que pide el reparto:
dirección, nº de paquete, destinatario y teléfono en formato internacional (`+34…`) para que el botón de
llamar funcione. Cubre QR con JSON, QR con `clave=valor`, código de barras + texto impreso, etiqueta sin
nº de envío y etiqueta con dos códigos (QR de datos + Code128 de tracking).

Dos fallos reales que destaparon esos tests y quedaron corregidos:
- `DIRECCION=C/ Rosales 8, 2ºC;CP=...` se cortaba en la coma (los valores sin comillas ahora admiten comas
  salvo que detrás empiece otra clave).
- Si la dirección venía del QR, el nombre del destinatario del texto impreso no se buscaba nunca.

**Nº de paquete a la vista**: aparece en "Edita la parada" y en el popup de entrega, y se copia al
portapapeles manteniéndolo pulsado.

**Pendiente de comprobar en el móvil**: el aspecto final de las pantallas y un escaneo real de etiqueta.

## 14. Sesión, rutas guardadas y orden óptimo real (2026-10-07)

Cuatro huecos que aparecieron al probar la app en la calle.

### 14.1 Sesión de repartidor

Antes había un único usuario demo creado al arrancar, y ruta, historial y tarifa eran globales.

- `SesionActivity` (Activity aparte, **no** destino del `nav_graph`): lista de repartidores de prueba y
  "Crear usuario". `MainActivity` sigue siendo el LAUNCHER y, **antes de inflar nada**, manda al selector
  si no hay sesión.
- Perfil → **Cerrar sesión**, con el nombre del repartidor como subtítulo.
- Al cambiar de usuario se para `GpsTrackingService`, se cierra el repositorio y se relanza `MainActivity`
  con `FLAG_ACTIVITY_CLEAR_TASK`. **No es opcional**: `RutaViewModel` se obtiene con
  `ViewModelProvider(requireActivity())` y guarda el repositorio en un campo final, así que sin destruir
  la Activity los fragments seguirían escribiendo en la carpeta del usuario anterior.

### 14.2 Varias rutas por repartidor

```
usuarios.json                 perfiles
u<idUsuario>/rutas.json       índice: ruta activa, último id y una ficha por ruta
u<idUsuario>/ruta_<id>.json   cada ruta con sus paradas
u<idUsuario>/historial.json   jornadas de ese repartidor
ruta.json.bak, usuario.json.bak   legado renombrado al migrar (NO se borra)
```

`AlmacenJson` es la única clase que sabe de ficheros y de Gson; las rutas de fichero se construyen con los
helpers estáticos de `RepositorioRutas`, nunca a mano. Si el índice se pierde o se corrompe,
`reconstruirIndice()` lo rehace escaneando los `ruta_*.json`.

Crear, abrir, duplicar, renombrar y borrar desde **el nombre de la ruta en la cabecera del panel** (ahora
pulsable) o desde el menú ⋮. Crear ruta pide solo nombre y **ciudad**: la ciudad no es adorno, sesga el
geocodificado, y sin ella una dirección como "calle de los pescadores 10" se va a la otra punta del país
(es el bug de los 1265 km de septiembre).

**Dos cambios que no se ven pero eran obligatorios:**
- El **historial pasa a ser por usuario y por ruta**. Antes `registrarHoy` guardaba una sola cifra por
  fecha: abrir otra ruta a media mañana ponía las entregas del día a cero. Ahora hay una entrada por día y
  ruta, y los totales suman.
- La **tarifa pasa a ser por usuario** (`tarifa_entrega_centimos_u<id>`).

**Migración de lo ya instalado** (`MigracionUsuarios`, idempotente, flag `migracion_v2_hecha` y además
protegida por la existencia de `usuarios.json` para aguantar una restauración de copia de seguridad): lee
`ruta.json` + `usuario.json` con el código antiguo, siembra los repartidores de prueba (ids 101-103 para no
chocar), conserva al usuario actual con id 1, mueve su ruta a `u1/ruta_1.json`, copia el historial, traslada
la tarifa y **renombra** los ficheros viejos a `.bak` en vez de borrarlos. Todo dentro de un try/catch: si
algo falla, los ficheros antiguos siguen intactos.

### 14.3 "Iniciar ruta" ordena por carretera de verdad

> **Sustituido el 24/12/2026.** `trip` ya no se usa: no sabía dónde acababa la ruta y con 15 paradas llegó a
> dar un orden un 15 % más largo. Ahora se piden a `table` los tiempos entre todas las paradas y el orden lo
> calcula `util/OrdenOptimo`, acabando en la parada marcada «Última».

La única optimización que había era vecino-más-cercano en **línea recta**, que ignora sentidos de calle y
giros prohibidos; OSRM solo se usaba para *dibujar* el orden ya decidido.

El servicio **`trip`** de OSRM —mismo servidor, sin clave— resuelve el problema del viajante sobre la red
real de calles. Comprobado contra el servidor con paradas desordenadas a propósito:

```
entrada:  ORIGEN, D(lejos), B, C, A(cerca)
GET .../routed-car/trip/v1/driving/{coords}?source=first&roundtrip=false&overview=false&steps=true
respuesta: waypoints[i].waypoint_index = 0, 4, 2, 3, 1   →   ORIGEN → A → B → C → D
```

- `source=first` fija tu posición actual como salida; `roundtrip=false` evita obligar a volver al origen.
- `trips[0]` tiene la misma forma que `routes[0]`, así que una sola petición da orden **y** polilínea: el
  parseo se reutiliza (`parsear(json, "trips", …)`).
- Límite medido: **100 coordenadas** (101 → `TooBig`). Con el origen, el lote son 99 paradas.

`OptimizadorRuta` (lógica pura, sin Android) arma el resultado en este orden: **completadas** (intactas) →
**PRIMERA** → **AUTOMÁTICO reordenadas por OSRM** → sin coordenadas → **ÚLTIMA**. Si el orden recibido es
incoherente —índice repetido o fuera de rango, lo que pasa cuando el GPS se engancha al mismo nodo que una
parada— devuelve `null` y se cae al orden en línea recta. Si se pasa de 100 puntos (paradas + posición):
línea recta para todas.

Al iniciar ruta **primero se reordena y después se marca iniciada**, para que la navegación no arranque con
el orden viejo; si todavía no hay fix de GPS se pide una lectura puntual con `UbicacionPuntual.pedir`.
Timeout de 25 s con token para ignorar respuestas tardías. El orden por cercanía en línea recta sigue
disponible en el menú ⋮ como opción sin red.

**Sin tráfico**: ningún servicio gratuito lo ofrece. OSRM ordena por tiempo de conducción respetando
sentidos, que es lo que de verdad cambia el recorrido en ciudad.

`optimizarPorCarretera` devuelve un **enum `ResultadoOrden`** (`POR_CARRETERA`, `SIN_POSICION`, `APROXIMADO`,
`RUTA_LARGA`, `SIN_CAMBIOS`, `SIN_PARADAS`, `EN_CURSO`, `CANCELADO`) con un aviso distinto para cada caso. Antes eran dos booleanos y "no hay nada que
ordenar" se anunciaba como éxito por carretera: el repartidor se fiaba de un orden que nadie había calculado.

### 14.4 El desplegable se recoge del todo

Se usan los tres estados nativos del `BottomSheetBehavior` y se elimina el truco que hacía inalcanzable la
posición intermedia:

| Estado | Altura visible |
|---|---|
| Recogido | **48 dp**, solo el asa → el mapa se ve entero |
| Medio | 58 % (40 % navegando) |
| Expandido | hasta 100 dp del borde superior, o justo debajo de la maniobra si ocupa más |

El asa cicla entre las tres. En cada cambio se recalculan la altura del mapa, la posición del botón de
centrar (con tope para que no se solape con la tarjeta de navegación) y el relleno inferior de la lista.
Durante la navegación no se reencuadra la cámara al mover el panel, para que el mapa no pegue saltos.

No se usa `hideable`: un deslizamiento accidental dejaría el panel irrecuperable sin añadir otro botón.

### 14.5 Verificación

`:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` → **BUILD SUCCESSFUL**, 0 errores de lint,
0 recursos sin usar, APK de 40,0 MB. **69 tests** (los 29 anteriores siguen pasando + 40 nuevos):

| Fichero | Qué asegura |
|---|---|
| `OptimizadorRutaTest` (9) | invariante de que no se pierde ni se duplica ninguna parada; se rechaza un orden con índice repetido, fuera de rango o de longitud incorrecta; PRIMERA/ÚLTIMA y las ya entregadas no se mueven; el troceado en lotes no pierde nada |
| `util/EnrutadorTablaTest` y `util/OrdenOptimoTest` | desde el 24/12/2026 sustituyen a `EnrutadorTripTest`: lectura de la tabla de tiempos y cálculo del orden |
| `data/DatosPorUsuarioTest` (14) | las rutas de un usuario no se ven desde otro; duplicar **clona** las paradas (marcar entregada en la copia no toca la original); el índice perdido se reconstruye; los ids nunca se repiten |
| `data/HistorialPorRutaTest` (10) | dos rutas el mismo día **suman**; abrir una ruta vacía no borra lo ya entregado hoy; se purga lo anterior a 120 días |

Dos cambios para poder probar esto sin emulador: `AlmacenJson` acepta una carpeta además de un `Context`, y
`testOptions.unitTests.isReturnDefaultValues = true` (si no, `android.util.Log` lanza `Stub!`). El `org.json`
de `android.jar` también es un stub, así que los tests usan `org.json:json` de verdad
(`testImplementation`), y por eso el parseo de `trip` se comprueba contra una respuesta real.

**Pendiente de comprobar en el móvil** (no se pudo instalar: el móvil no respondía por WiFi, con la
depuración inalámbrica aparentemente apagada):
1. **Migración**: entrar directo con tu ruta, tus entregas marcadas y tu tarifa; en `filesDir` deben
   aparecer `u1/ruta_1.json` y `ruta.json.bak`.
2. **Sesión**: cerrar sesión, entrar con otro repartidor y ver *sus* rutas e historial.
3. **Rutas**: crear "Ruta tarde", añadir una parada escaneando, volver a la otra y comprobar que cada una
   conserva las suyas tras cerrar y abrir la app.
4. **Orden**: con varias paradas, "Iniciar ruta" → progreso, lista reordenada desde tu posición y polilínea
   coherente con los sentidos. En modo avión → aviso de "orden aproximado".
5. **Desplegable**: tres posiciones estables; en la mínima se ve el mapa entero y el botón de centrar no se
   solapa.

## 15. Auditoría y plan de mejora (2026-12-23)

Tres auditorías independientes (datos, ruta/GPS, pantallas) más un recorrido en emulador. La base era sana
(69 tests, 0 errores de lint), pero había fallos que en la calle cuestan datos o llevan a otra dirección.

**Bloque 1 — No perder datos**
- [x] Escritura atómica de los JSON; un fichero ilegible se aparta como `.corrupto`, no se sobrescribe.
- [x] Cambiar de ruta o editar mientras se calcula el orden no mezcla ni pisa paradas.
- [x] "Ruta de ejemplo" crea una ruta nueva en vez de borrar la actual.
- [x] Entregas, km y ganancias se cuentan por día y suman todas las rutas; duplicar una ruta no copia entregas.
- [x] Ids de ruta que no se reutilizan; la migración verifica antes de renombrar.
- [x] Los datos de destinatarios no van sin cifrar a la copia de seguridad en la nube.

**Bloque 2 — No ir a la dirección equivocada**
- [x] Escáner: no confundir remitente y destinatario, no mutilar nombres, reconocer "C/ MAYOR 12", teléfono correcto.
- [x] Cambiar dirección no conserva las coordenadas antiguas; piso y puerta no se pierden.
- [x] La ciudad de la ruta orienta la búsqueda cuando no hay otra referencia.
- [x] La navegación solo dice "Has llegado" en la parada que toca, o en otra pendiente si te detienes en ella.

**Bloque 3 — GPS y navegación fiables**
- [x] El servicio GPS sigue siempre a la ruta: se recupera al reabrir y se apaga al cambiar o terminar.
- [x] Sin red: distancia en línea recta y reintento automático. Ubicación apagada: se avisa.
- [x] Al completar la última parada se ofrece terminar la ruta.
- [x] Doble toque sin cierres inesperados.

**Bloque 4 — UX**
- [x] Primer uso: ruta vacía con explicación y botones, mapa centrado en la zona y no en el mundo.
- [x] Fuera los botones que no hacían nada ("Cargar vehículo", "Ajustar", Soporte).
- [x] Deshacer tras marcar una entrega; confirmar al parar con pendientes y al reiniciar una parada.
- [x] Objetivos táctiles de 48 dp, contraste AA en claro y oscuro, paneles con scroll.
- [x] Tarifa con coma decimal, "pantalla encendida" que no se apaga sola, informe que no sale vacío, WhatsApp con prefijo.

**Fuera de alcance**: backend y seguimiento en tiempo real, tráfico, minificar la versión release.

### 15.1 Verificación (2026-12-23)

`:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` → correcto, **111 tests** (antes 69), 0 errores de lint.
QA independiente en emulador Android 15, dos rondas: ningún cierre de la app.

El QA encontró además, y quedó corregido:
- Una única coincidencia en otro municipio se guardaba sin avisar (`GeocoderUtils.esDudosa`): ahora pregunta.
- "Has llegado" también a 35 m de la parada, no solo del final del trazado en la calzada.
- El GPS arranca si el permiso se concede con la ruta en curso; aviso de "Sin permiso" / "Ubicación apagada".
- La hoja de entrega enseña destinatario, código de puerta y nota, y deja editar la parada en ruta.
- Botones Iniciar / Parar / Siguiente siempre visibles. "Siguiente parada" abre Google Maps o Waze y, al llegar, pasa a "Marcar entrega" (24/12/2026).
- Paradas añadidas sin red: marca "Sin ubicación" y se sitúan solas al volver la conexión.
- App fijada en vertical: en horizontal no cabían la lista ni los botones.

**Sin comprobar** (hace falta móvil y calle): escaneo real de etiquetas, conducción continua y desvíos, aviso
"Sin señal GPS" con pérdida real, batería, llamada/WhatsApp/correo, migración desde la versión con `ruta.json`, y
cambiar de ruta justo mientras se calcula el orden (solo cubierto por tests).

**Menores pendientes**: ninguno; los tres que quedaban (panel sobre la maniobra, km de "Mis rutas" y aviso al
borrar la ruta en curso) se corrigieron el 24/12/2026.

## 16. Estado actual (2026-12-24)

**Añadido desde la auditoría**
- [x] Orden óptimo con la tabla de tiempos de OSRM y cálculo propio (`OrdenOptimo`), respetando la última parada.
- [x] "Ir ahora a esta parada", para cuando un cliente espera antes; reordena el resto.
- [x] "Reoptimizar en cada parada" (Perfil, apagado por defecto).
- [x] Navegación con Google Maps o Waze a un toque. El mapa de dentro sigue siendo OpenStreetMap.
- [x] "Simular recorrido" (solo en la versión de pruebas), para probar sin moverse.
- [x] Icono propio: la ruta dibuja una S y acaba en un pin.
- [x] GitHub Actions: tests, APK firmado y versión en Releases con cada cambio de la app en `main` o `Desarrollo`.
- [x] README y prototipo del diseño en `diseno/index.html`.

**Revisión del diseño (24/12/2026)**: claro, oscuro y letra al 150 %, en emulador. Corregido:
- El panel desplegado tapaba la maniobra, también con letra normal; ahora se para debajo.
- La distancia al giro, el dato que se mira conduciendo, pasa de 12 a 20 sp y en blanco.
- Los números de parada, en el color de la paleta, bajaban hasta 2,2:1 de contraste; ahora van en el color del texto.
- La hoja de entrega mostraba la hora actual; ahora, la de llegada prevista o la de entrega.
- "Mis rutas": la activa arriba, después las más recientes, con fecha para distinguir las del mismo nombre.
- Interruptores apagados visibles, textos sin cortar con letra grande y "Limpiar búsqueda" solo si hay búsqueda.

**Pendiente**
- [ ] Probar en la calle: conducción y desvíos, pérdida de GPS, batería, etiqueta real, llamada, WhatsApp y correo.
- [ ] Waze (no está instalado en los móviles de prueba) y migración desde la versión con `ruta.json`.
- [ ] Reducir la versión release (`minifyEnabled`).
- [ ] Rutas de más de unas 98 paradas: por encima solo se ordenan en línea recta.

