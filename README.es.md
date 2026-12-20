# Ritmo

[Русский](README.md) · [English](README.en.md) · [Español](README.es.md) · [Deutsch](README.de.md) · [日本語](README.ja.md) · [Français](README.fr.md) · [Português](README.pt.md) · [Italiano](README.it.md)

Aplicación Android para correr y caminar: pulso por Bluetooth, cadencia por el acelerómetro del teléfono,
velocidad y ritmo por GPS, entrenamientos por intervalos con entrenador de voz y metrónomo, historial
con mapa y gráficos, exportación a GPX y FIT.

La aplicación es totalmente local: sin cuentas, servidores, analíticas ni sincronización en la nube.
Todos los entrenamientos, ajustes y grabaciones se guardan en el dispositivo.

- **Nombre:** Ritmo
- **Paquete:** `com.example.pulse`
- **Versión:** 1.2.2 (versionCode 5)
- **Android mínimo:** 8.0 (API 26)
- **Android objetivo:** 16 (API 36)
- **Idiomas de la interfaz:** ruso, inglés, español, alemán, japonés, francés, portugués, italiano (Ajustes → Idioma; por defecto, el idioma del sistema)

## Capturas

| Monitor | Entrenamientos |
|---|---|
| <img src="docs/screenshots/monitor.png" width="300" alt="Monitor"> | <img src="docs/screenshots/workouts.png" width="300" alt="Entrenamientos"> |

| Historial | Ajustes |
|---|---|
| <img src="docs/screenshots/history.png" width="300" alt="Historial"> | <img src="docs/screenshots/settings.png" width="300" alt="Ajustes"> |

---

## Contenido

- [Funciones](#funciones)
- [Pantallas](#pantallas)
- [Requisitos](#requisitos-del-dispositivo)
- [Instalación](#instalación)
- [Compilación desde el código](#compilación-desde-el-código)
- [Pruebas](#pruebas)
- [Primeros pasos](#primeros-pasos)
- [Permisos](#permisos)
- [Estructura del proyecto](#estructura-del-proyecto)
- [Arquitectura](#arquitectura)
- [Datos guardados y formatos](#datos-guardados-y-formatos)
- [Tecnologías](#tecnologías)
- [Privacidad](#privacidad)
- [Limitaciones](#limitaciones)
- [TODO](#todo)
- [Desarrollo](#desarrollo)
- [Licencia](#licencia)

---

## Funciones

### Sensores y medición

- **Banda de pulso Bluetooth LE** — perfil estándar Heart Rate Service (`0x180D`),
  medición (`0x2A37`). Funciona con cualquier banda pectoral, reloj o sensor óptico compatible.
- **Búsqueda y conexión del sensor** desde los ajustes, con nivel de señal (RSSI), tiempos límite
  de escaneo y conexión.
- **Reconexión automática** al último sensor al abrir la app, al activar Bluetooth y durante el entrenamiento,
  con retardo creciente de 5 a 60 segundos.
- **Obsolescencia de datos** contra lecturas congeladas: el pulso y la velocidad se ocultan si no se
  actualizan en 10 segundos; un punto GPS se considera viejo a los 5 segundos.
- **Cadencia sin footpod** — por el acelerómetro del teléfono: detector de pasos, cadencia como mediana
  de la duración de la zancada (par de pasos) — robusta ante intervalos cortos/largos alternados,
  pasos omitidos y duplicados; puesta a cero tras 3 segundos sin pasos, suavizado configurable
  y un valor suavizado aparte de 10 segundos para el metrónomo.
- **Velocidad y ritmo por GPS** — estimación por desplazamiento entre puntos con precisión y velocidad
  Doppler, suavizado y corte de parada (bajo 1,8 km/h la velocidad se muestra como 0).
- **Distancia por la ruta, no por integral de velocidad** — la ruta se suma por desplazamientos entre
  puntos GPS aceptados, con umbral de ruido (~3 m, crece con peor precisión) y rechazo de atípicos.
  Las pausas, giros y pérdidas ya no añaden metros fantasma, y el total coincide con la longitud
  de la misma ruta en GPX. Sin GPS (cinta) se calcula por la velocidad guardada.
- **Control de calidad del GPS** — la ruta y la velocidad empiezan solo tras dos puntos precisos
  consecutivos. Tras una pérdida mayor que el tiempo configurado no se escriben ruta ni velocidad
  y se abre un segmento nuevo al volver la señal: la distancia desconocida nunca entra en el total.
  Los saltos imposibles de alcanzar a la velocidad actual se descartan como suplantación.
  Un receptor congelado tras una parada larga se reconoce como recuperación, no teletransporte.
- **Rupturas honestas de ruta** — con pérdida de GPS, línea del mapa, coloreado del historial y GPX/FIT
  se parten en segmentos en vez de conectar puntos a través de distancia desconocida.
- **Longitud media de zancada** — ruta recorrida con cadencia conocida dividida por los pasos estimados.
  Oculta por debajo de 20 m o 20 pasos para que el ruido no dé una «zancada» de un kilómetro.
- **Velocidad máxima y media en movimiento** — en el resumen se ven la máxima y la media en movimiento
  (las paradas no la arrastran hacia abajo).
- **Temperatura del aire** — sensor `TYPE_AMBIENT_TEMPERATURE` si existe y da valores plausibles;
  si no, el tiempo actual de Open-Meteo por un punto GPS preciso (hasta 50 m). Se muestra en el monitor,
  se guarda en cada muestra y en el historial sale la media.
- **Desnivel** — por barómetro (`TYPE_PRESSURE`) o altitud GPS. Pasos menores de 3 m se ignoran
  y saltos mayores de 30 m se consideran error del sensor.

### Pantalla del monitor

- Mapa OpenStreetMap (osmdroid) con posición actual y ruta. El mapa se mueve y amplia con gestos;
  tras moverlo se detiene el centrado automático y un botón abajo a la derecha devuelve a la posición.
- Pulso, cadencia, velocidad y ritmo en tarjetas grandes, cada una ocultable.
- En la cabecera: estado del sensor a la izquierda, temperatura del aire a la derecha.
- Gráfico combinado de indicadores del último minuto.
- Grosor, transparencia y color de la línea de ruta configurables.
- **Oscurecimiento del mapa** (0–90 %, por defecto 35 %): las teselas se atenúan y la ruta y el marcador
  quedan brillantes.
- Modo «mantener pantalla encendida» (`FLAG_KEEP_SCREEN_ON`) para carreras largas.
- Avisos de GPS sobre el mapa: «Esperando GPS…» o «GPS desactivado: activa la ubicación».
  Con precisión insuficiente el marcador y la velocidad se ocultan.
- **Botón «Iniciar grabación»** abajo: inicia al instante una grabación libre — un bloque, un intervalo
  sin límite de tiempo y sin objetivo.

### Entrenamientos

- Lista de planes; el botón **«Crear plan de entrenamiento»** está fijado abajo.
- Constructor de planes: un entrenamiento consta de **bloques** con repeticiones; un bloque, de **intervalos**.
  La fila de bloque es compacta; el número cambia con −/+ o a mano (1–99).
- Un intervalo dura unos segundos o **hasta pulsar el botón**.
- Objetivo del intervalo con chips («Objetivo»):
  - **zona de pulso** (mín–máx lpm);
  - **ritmo** (mín–máx por kilómetro);
  - **velocidad** (mín–máx km/h);
  - **«Sin objetivo»**.
- Durante el intervalo se muestra la guía: «en zona», «acelera», «frena» o
  «sin datos: conecta el sensor» (separado para pulso, ritmo y velocidad).
- Anuncio de voz del inicio de cada intervalo y su objetivo con el valor actual cuando está disponible:
  «Calentamiento. Pulso actual 162, objetivo 130–135».
- **Cuenta atrás del final** a 1 hora, 30, 10, 5 y 2 minutos, 1 minuto, 30, 15, 10, 5 segundos
  y los últimos 4–1 segundos; a los 30 segundos también se nombra el siguiente intervalo.
- Botones manuales «Pausa / Continuar», «Terminar intervalo» y «Terminar entrenamiento».
- **Pausa automática**: parada tras 5 segundos sin moverse (bajo 0,3 m/s) y reanudación tras 2 segundos
  de movimiento (sobre 1,0 m/s). Sin velocidad GPS se usa la cadencia.
- **Metrónomo de cadencia**: clics al ritmo objetivo del intervalo con límite de cambio de tempo.
  Modos: «paso», «par de pasos» y «dos tonos»; por defecto «paso».
- Protección contra arranque accidental: sin permisos de sensores/ubicación la app avisa de que la
  grabación irá sin pulso, cadencia ni ruta GPS.
- Confirmación al salir y al descartar grabaciones cortas (<500 m).
- La grabación sobrevive a la muerte del proceso: las muestras se añaden a un diario en disco
  y se restauran al abrir la app.

### Entrenador de voz

- Síntesis de voz en el idioma elegido de la app (TTS de Android) con categorías de volumen separadas:
  guías, kilómetros, otros mensajes, metrónomo.
- Frases configurables para acelerar, frenar y elogiar; variantes separadas por comas al azar.
- Guías fuera del objetivo con ajustes separados (primera guía, repetición, valor actual, límite).
  Cerca del límite se repiten más seguido: desviación <2 % el doble de seguido, 2–3 % una vez y media
  (porcentaje del límite más cercano).
- Elogio por mantenerse en zona: cada 2 minutos nombra la media del tiempo en zona.
- **Anuncio de recuperación**: tras estar fuera del objetivo más que el umbral (ajuste, por defecto 40 s)
  y volver a la zona durante la confirmación (ajuste, por defecto 10 s), dice el valor actual.
- **Anuncios por kilómetro**: distancia total, ritmo medio, pulso medio y marcas de récord,
  cada uno activable. Los números se dicen con palabras en ruso; en otros idiomas, con cifras.
- Si faltan datos de voz del idioma elegido, se muestra una explicación con botón de instalación.

### Historial

- Lista de entrenamientos guardados con fecha, nombre, tiempo, distancia y medias.
- **Estadísticas**: tarjeta superior con totales (km, tiempo, nº de entrenamientos), medias, mes y año
  actuales comparados con el periodo anterior, tablas por meses y años.
- Resumen detallado: tiempo, distancia, ritmo y velocidad, pulso, cadencia, velocidad máxima, media en
  movimiento, zancada media, temperatura, desnivel, parciales por kilómetro.
- **Elogio por récord** frente a entrenamientos del mismo tipo (año, mes, semana).
- Tiempo en zonas de pulso.
- Gráficos de pulso, cadencia y velocidad con zoom por rango seleccionado.
- **Ruta coloreada por velocidad** (lento azul, rápido rojo; percentiles 5–95).
- **Exportación GPX** con parámetros elegibles y **exportación FIT** compatible con Garmin.
- **CSV del acelerómetro** cuando se guardó.
- **Instantánea PNG** del resumen en la galería (Android 10+: Imágenes/Ritmo).
- Borrado de grabaciones.

### Ajustes

| Sección | Qué se configura |
| --- | --- |
| Sensores y GPS | Conexión del sensor de pulso, frecuencia de registro, suavizado de cadencia y velocidad, calidad GPS (precisión, pérdida de señal, anti-suplantación) |
| Entrenador de voz | Voz, anuncios de intervalos, frecuencia y detalles de guías, frases, anuncios kilométricos; dentro — «Volumen» |
| Idioma | Sistema (automático) o uno de 8 idiomas de interfaz y voz |
| Zonas de pulso | Edad, fórmula de pulso máximo, límites manuales de cinco zonas |
| Entrenamiento | Arriba — «Metrónomo de cadencia» (activación, paso máximo), abajo — pausa automática |
| Pantalla | Arriba — «Línea de ruta» (grosor, transparencia, color) y «Mapa» (oscurecimiento con vista previa), abajo — gráficos del monitor y pantalla siempre encendida |
| Acerca de | Arriba — «Copia de seguridad» completa/solo ajustes/solo entrenamientos (restauración con detección automática, ajustes de exportación GPX, importar entrenamiento); abajo — versión, modo demo oculto, trabajo en segundo plano |

- **Zonas de pulso**: máximo por `205.8 − 0.685 × edad`, cinco zonas del 50–60 % al 90–100 %;
  límites manuales validados (10 valores, 30–230 lpm, crecimiento monótono).
- **Calidad GPS**: activación general; precisión máxima (15/25/40 m), tiempo de pérdida (10/15/30 s)
  y velocidad mínima de salto plausible (30/50/80 km/h).
- **Modo demo sin sensor**: pulsa 10 veces la tarjeta de versión en Acerca de para desbloquear
  pulso (y cadencia sin acelerómetro) simulados.

### Fiabilidad

- Los motores viven en el scope de la aplicación, no de la pantalla: el entrenamiento y la conexión
  sobreviven a la recreación de la actividad.
- **Servicio en primer plano** con tipos `location` y `connectedDevice`, notificación y `WakeLock`
  durante el entrenamiento; la notificación se actualiza cada segundo con botones Pausa/Terminar.
- **Diario en disco** (`meta.json` + `samples.jsonl`) escrito línea a línea; si el proceso muere,
  al abrir la app el diario se convierte en grabación normal.
- Escrituras atómicas de archivos (temporal + `fsync` + renombrar).
- Las grabaciones dañadas se renombran a `*.json.corrupted` en vez de desaparecer.
- La restauración de copia valida todo antes de tocar archivos y revierte en caso de fallo.
- **Actualizaciones automáticas**: al abrir (versiones de release) la app consulta GitHub Releases;
  si hay versión nueva no descartada, ofrece descargar el APK dentro de la app y abrir el instalador
  del sistema. Los builds de depuración omiten la comprobación.

---

## Pantallas

| Pantalla | Propósito |
| --- | --- |
| **Monitor** | Mapa (movimiento y centrado libres), pulso, cadencia, velocidad/ritmo actuales, gráficos del último minuto |
| **Entrenamientos** | Lista de planes, crear y editar, compartir plan como archivo, lanzar entrenamiento por intervalos, guías de objetivo, resumen final |
| **Historial** | Estadística global (total, mes, año, comparación de periodos), grabaciones: resumen, parciales, zonas, gráficos, mapa, exportación GPX/FIT, instantánea en galería |
| **Ajustes** | Sensores, voz con volumen, idioma, zonas, entrenamiento con metrónomo, pantalla; en «Acerca de» — copia de seguridad y trabajo en segundo plano |

La navegación es una barra inferior con cuatro pestañas. Sin permisos de Bluetooth/ubicación,
al abrir se muestra un diálogo con «Permitir» y «Más tarde».

---

## Requisitos del dispositivo

- Android 8.0 (API 26) o superior.
- **Bluetooth LE** es necesario para la banda de pulso (`required="true"`): la tienda no ofrecerá
  la app en dispositivos sin BLE; al instalar el APK manualmente simplemente no habrá sensor.
- **GPS** es opcional en el manifiesto: sin él funcionan pulso y cadencia, pero no hay ritmo,
  velocidad, ruta ni exportación GPX/FIT.
- **Acelerómetro** — para la cadencia; sin él simplemente no se calcula.
- Banda de pulso con perfil Heart Rate Service. ANT+ y protocolos propios no se admiten.

---

## Instalación

### APK listo

```bash
# Windows
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Linux / macOS
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Después abre «Ritmo», concede los permisos y conecta la banda en **Ajustes → Sensores y GPS → Sensor de pulso**.

### Compilación en Android Studio

1. Abre la carpeta del proyecto en Android Studio (Koala Feature Drop 2024.1.2 o superior).
2. Espera a que Gradle sincronice: el SDK 36 se descargará automáticamente.
3. Ejecuta la configuración `app` en un dispositivo Android 8.0+.

---

## Compilación desde el código

### Requisitos

| Componente | Versión |
| --- | --- |
| JDK | 17 (obligatorio: `sourceCompatibility`/`jvmTarget` 17) |
| Android SDK Platform | 36 |
| Android Gradle Plugin | 8.5.2 |
| Gradle | 8.9 (vía wrapper) |
| Kotlin | 2.0.20 |
| Compose BOM | 2024.09.02 |

### Línea de comandos

```bash
# ruta al Android SDK: archivo local.properties o variable ANDROID_HOME
# local.properties lo crea Android Studio automáticamente y no entra en git

# Windows
gradlew.bat assembleDebug

# Linux / macOS
./gradlew assembleDebug
```

APK listo: `app/build/outputs/apk/debug/app-debug.apk`.

Otros comandos útiles:

```bash
gradlew.bat assembleRelease     # build de release (R8 + shrink; firma desde env KEYSTORE_*)
gradlew.bat installDebug        # compilar e instalar en un dispositivo conectado
gradlew.bat clean               # limpiar artefactos
```

Build de release: minificación R8 y shrink de recursos activados (`app/proguard-rules.pro` no ofusca
las clases de la app: los nombres de enum se usan en ajustes guardados). La firma viene de las variables
`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (en CI, secretos del repositorio);
sin ellas se compila un APK sin firmar. CI firma automáticamente cuando existe el secreto `KEYSTORE_BASE64`.

---

## Pruebas

El proyecto tiene 56 archivos de pruebas y 521 tests JVM (`app/src/test`, JUnit 4 + Robolectric)
más 8 tests instrumentados (`app/src/androidTest`). Cubren la lógica verificable sin dispositivo:
distancia por ruta, filtro de calidad GPS y rupturas de segmentos, detector de pasos y suavizado,
estimación de velocidad, parser de pulso, zonas de pulso, estadísticas y parciales (incluidos zancada
media y desnivel), coloreado de ruta por velocidad, formato y reglas de la petición de tiempo,
formatos GPX/FIT, diario de registro, copias de seguridad, lógica del entrenador de voz, metrónomo,
pausa automática, guías, navegación de ajustes y elección de récord para elogiar.
El código glue (motores, TTS, metrónomo, servicio en primer plano, cliente BLE, ViewModels) está
además cubierto por tests Robolectric en el paquete `glue`; la cobertura la reporta Kover
(`koverXmlReport`/`koverHtmlReport`): ~80 % de líneas sin la UI (~40 % con la UI).

```bash
# todas las pruebas
gradlew.bat testDebugUnitTest

# una clase
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest"

# un test
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest.kilometerSplitFreezesAndNewKmStarts"
```

Informe HTML: `app/build/reports/tests/testDebugUnitTest/index.html`.

Los tests JVM usan la biblioteca real `org.json`, así que no necesitan emulador.

Los tests instrumentados (`app/src/androidTest`, JUnit4 + `androidx.test` + Compose UI test)
se ejecutan en emulador/dispositivo: `gradlew.bat connectedDebugAndroidTest`. Informe:
`app/build/reports/androidTests/connected`.

---

## Primeros pasos

1. **Instala la app** y ábrela.
2. **Concede los permisos** en el diálogo inicial: Bluetooth y ubicación. Las notificaciones
   pueden concederse después.
3. **Conecta la banda de pulso**: Ajustes → Sensor de pulso → Buscar sensores. Asegúrate de que la banda
   está puesta y humedecida y de que Bluetooth está activado. Elige el dispositivo de la lista.
4. **Comprueba el monitor**: pestaña Monitor. La fila de estado muestra el sensor, el mapa el GPS;
   en la calle espera unos segundos: la grabación empieza tras dos puntos GPS precisos seguidos.
5. **Grabación rápida**: el botón «Iniciar grabación» abajo del monitor inicia una grabación libre.
6. **Crea un entrenamiento**: pestaña Entrenamientos → «Crear plan de entrenamiento» abajo →
   añade bloques e intervalos, define duración y objetivo.
7. **Lánzalo** con Iniciar: la app avisará si faltan sensores. Sigue las guías y la voz.
8. **Guarda** la grabación al terminar y ábrela en Historial: mapa, gráficos, zonas,
   exportación GPX/FIT e instantánea.
9. **Haz una copia**: Ajustes → Acerca de → Copia de seguridad → «Crear copia de seguridad».

Consejo: para una grabación fiable en segundo plano, exime la app de la optimización de batería
(Ajustes → Acerca de → «Añadir a excepciones de batería») y permite las notificaciones.

---

## Permisos

| Permiso | Para qué |
| --- | --- |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) | Búsqueda y conexión de la banda |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (antes de Android 12, `maxSdkVersion=30`) | Lo mismo en versiones antiguas |
| `ACCESS_FINE_LOCATION` | Ruta GPS, velocidad y ritmo; también para escanear BLE antes de Android 12 (`neverForLocation`) |
| `ACCESS_COARSE_LOCATION` | Ubicación aproximada como respaldo |
| `POST_NOTIFICATIONS` | Notificación persistente del entrenamiento |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Funcionamiento en segundo plano |
| `REQUEST_INSTALL_PACKAGES` | Instalar actualizaciones descargadas (confirma el instalador del sistema) |
| `WAKE_LOCK` | Pantalla y proceso despiertos durante la grabación |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Sugerir desactivar el ahorro agresivo de batería |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Guardar la instantánea PNG en versiones antiguas |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Teselas de OpenStreetMap, temperatura de Open-Meteo, comprobación y descarga de actualizaciones |

Los permisos se piden cuando hacen falta: Bluetooth al buscar el sensor, ubicación al primer inicio
de grabación, notificaciones al arrancar el servicio.

---

## Estructura del proyecto

```
rythm/
├── app/
│   ├── build.gradle.kts              # configuración del módulo, dependencias
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # permisos, actividad, servicio, FileProvider
│       │   ├── res/values*/strings.xml  # textos de la UI en ru/en/es/de/ja/fr/pt/it
│       │   └── java/com/example/pulse/
│       │       ├── MainActivity.kt        # punto de entrada, configuración osmdroid, envoltura de locale
│       │       ├── PulseApplication.kt    # singletons de motores
│       │       ├── PulseEngine.kt         # pulso, cadencia, GPS, gráficos, demo
│       │       ├── WorkoutEngine.kt       # máquina de estados del entrenamiento por intervalos, registro
│       │       ├── PulseViewModel.kt      # estado del monitor/ajustes
│       │       ├── WorkoutsViewModel.kt   # lista de planes, lanzamiento, copias
│       │       ├── HistoryViewModel.kt    # historial, exportación GPX/FIT
│       │       ├── ble/                   # cliente BLE, parser Heart Rate, modelos
│       │       ├── cadence/               # detector de pasos, tracker, suavizado
│       │       ├── location/              # velocidad GPS, estimador por desplazamiento, suavizado
│       │       ├── weather/               # temperatura actual de Open-Meteo
│       │       ├── workout/               # planes, estadísticas, registro, zonas, exportación
│       │       ├── voice/                 # TTS, lógica de guías, anuncios kilométricos
│       │       ├── backup/                # formato ZIP de copias y gestor
│       │       ├── update/                # comprobación de releases de GitHub y descarga del APK
│       │       ├── service/               # servicio en primer plano del entrenamiento
│       │       ├── settings/              # SharedPreferences y ajustes, idioma de la app
│       │       └── ui/                    # pantallas Compose, mapa, gráficos, tema
│       └── test/java/com/example/pulse/   # tests JVM incl. tests Robolectric de glue
├── gradle/wrapper/                       # Gradle 8.9
├── build.gradle.kts                     # versiones de plugins
├── settings.gradle.kts                  # rootProject.name = "Pulse"
└── gradlew, gradlew.bat
```

---

## Arquitectura

- **Un módulo** `:app`, sin módulos de biblioteca, frameworks de DI ni librerías de navegación.
- **Motores a nivel de aplicación** (`PulseEngine`, `WorkoutEngine`) se crean perezosamente en
  `PulseApplication` y mantienen el estado en `StateFlow`. Las pantallas los reciben vía ViewModels,
  así la grabación no se interrumpe al recrear la UI.
- **ViewModels** finos: recogen Flows, procesan acciones, coordinan exportación y copias.
- **UI Compose** sin layouts XML: la navegación es un `when` por pestaña; el estado se conserva
  con `rememberSaveable` / `SaveableStateHolder`.
- **Almacenamiento** sin Room ni bases de datos: `SharedPreferences` para ajustes,
  archivos JSON en el directorio interno para planes y grabaciones.
- **La lógica pura está en clases sin dependencias de Android** (`SpeedSmoother`, `CadenceSmoother`,
  `StepDetector`, `WorkoutStats`, `HrZones`, `GpxExport`, `FitExport`, `AutoPauseLogic`,
  `IntervalCountdownLogic`, `VoiceCoachLogic`, `InZonePraiseLogic`, `GoalRecoveryLogic`,
  `CadenceMetronomeLogic`, `KilometerAnnouncement`), cubierta por tests JVM normales.
  Las plantillas de frases localizadas se pasan como parámetros data-class con valores rusos
  por defecto, para que los tests sigan funcionando.

---

## Datos guardados y formatos

Todos los datos están en el directorio interno de la app (`filesDir`) y no se envían a ninguna parte.

### Grabaciones de entrenamiento

`filesDir/recordings/workout_<yyyyMMdd_HHmmss_SSS>.json`:

```json
{
  "workout": "Interval workout",
  "startedAt": 1730000000000,
  "finishedAt": 1730001800000,
  "periodMs": 1000,
  "samples": [
    { "t": 0, "hr": 96, "lat": 55.75, "lon": 37.62, "speedKmh": 9.4, "cadence": 164,
      "tempC": 18.5, "altM": 156.2, "ts": 1730000000000 }
  ]
}
```

- `t` — milisegundos desde el inicio;
- `hr` — lpm; `cadence` — pasos/min; `speedKmh` — km/h; `ts` — hora absoluta de la muestra;
- `tempC` — temperatura del aire, °C: sensor del teléfono o Open-Meteo por GPS
  (una vez con el primer punto preciso y luego cada 15 minutos);
- `altM` — altitud, m: barómetro o altitud GPS;
- `lat`/`lon` — coordenadas (con GPS);
- los campos ausentes se omiten, no se escriben como `null`; las grabaciones antiguas sin
  `cadence`/`tempC` se siguen leyendo.

Junto a cada grabación hay `<nombre>.accel.csv` — muestras crudas del acelerómetro (~50 Hz)
para diagnosticar la cadencia. No forma parte de las copias; una grabación sin él funciona igual.

### Diario de un entrenamiento sin terminar

`filesDir/recordings/pending/<startedAtMillis>/`: `meta.json`, `samples.jsonl` (añadido por muestra,
con `fsync` periódico), `accel.csv`. Al abrir la app se convierten en grabaciones normales;
los vacíos se borran y los corruptos se renombran a `*.json.corrupted`.

### Planes de entrenamiento

`filesDir/workouts.json` — un array JSON de entrenamientos con bloques e intervalos.
Tipos de objetivo: `hr` (lpm mín/máx), `pace` (s/km mín/máx), `speed` (km/h mín/máx).
Un intervalo sin `durationSeconds` dura hasta pulsar el botón. Los planes importados se validan
semánticamente (bloques/intervalos no vacíos, repeticiones 1–99, rangos de objetivo finitos y ordenados).
En el primer arranque se crea un plan de ejemplo.

### Copia de seguridad

Se crea mediante el diálogo de guardar del sistema; tres tipos: completa, solo ajustes, solo entrenamientos.
El ZIP contiene `manifest.json`, `settings.json`, `workouts.json` y `recordings/*.json`.
La composición se detecta por los archivos presentes, no solo por el campo `scope`. La restauración
valida todo el JSON primero, sustituye planes/ajustes si están, añade las grabaciones del historial
(saltando las de igual nombre) y revierte en caso de fallo. Límites de seguridad: máximo 5000 entradas
y 128 MB descomprimidos, topes por entrada (manifest 64 KB, ajustes 1 MB, planes 16 MB, grabación 32 MB),
sin rutas absolutas, `..` ni barras invertidas. La restauración se bloquea mientras hay un entrenamiento en curso.

### Exportación

- **GPX 1.1** — solo con coordenadas. Coordenadas y hora siempre; pulso (`gpxtpx:hr`),
  cadencia (`gpxtpx:cad`, en rpm), temperatura (`gpxtpx:atemp`), altitud (`ele`) y velocidad
  (`gpxtpx:spd`, m/s) se eligen en Ajustes → Acerca de → Copia de seguridad → Exportación GPX.
- **FIT** — archivo binario con cabecera válida (firma `.FIT`, CRC) y el conjunto básico de mensajes:
  `file_id`, eventos de inicio/parada, `record` por muestra (timestamps estrictamente crecientes),
  `lap` y `session`.
- **CSV** — muestras crudas del acelerómetro, cuando se guardaron (~5–6 MB por hora).
- **Plan de entrenamiento (JSON)** — botón Compartir en la lista; se importa en
  Ajustes → Acerca de → Copia de seguridad.
- **PNG** — instantánea del resumen guardada en la galería vía `MediaStore` (Android 10+: Imágenes/Ritmo).

Los archivos de exportación se escriben en `cacheDir/exports/` con nombres saneados y se comparten
vía `FileProvider`.

### Comprobación de actualizaciones

Al abrir la app (solo builds de release) se consulta
`api.github.com/repos/Gavabkv/rythm/releases/latest`, se compara la etiqueta con la versión instalada
y, si es más nueva y no fue descartada antes, se ofrece descargar el APK del release dentro de la app
y abrir el instalador del sistema.

---

## Tecnologías

- **Kotlin 2.0.20**, JDK 17, Gradle 8.9, AGP 8.5.2.
- **Jetpack Compose** + Material 3 (`compose-bom 2024.09.02`), `material-icons-extended`.
- **AndroidX**: `core-ktx`, `activity-compose`, `lifecycle-viewmodel-compose`,
  `lifecycle-runtime-compose`.
- **Coroutines / Flow**: `StateFlow` para el estado, `SupervisorJob` para los motores.
- **osmdroid 6.1.20** — mapa OpenStreetMap; teselas en caché en `cacheDir`.
- **Bluetooth LE / GATT** — banda de pulso.
- **SensorManager** — cadencia por acelerómetro, altitud por barómetro, temperatura del aire.
- **HttpURLConnection + org.json** — temperatura de Open-Meteo y comprobación de actualizaciones de GitHub.
- **LocationManager (GPS)** — velocidad, ritmo, ruta.
- **TextToSpeech** en el idioma elegido de la app — entrenador de voz.
- **SoundPool** — metrónomo de cadencia.
- **SharedPreferences + org.json** — ajustes y datos; sin Room, Retrofit ni Firebase.

---

## Privacidad

- Sin registro, cuentas, analíticas, publicidad ni rastreo.
- Los datos de entrenamientos, ajustes y grabaciones nunca salen del dispositivo; la red solo se usa para
  teselas de OpenStreetMap, la temperatura de Open-Meteo (coordenadas redondeadas a ~11 m, sin identificadores)
  y la comprobación/descarga de actualizaciones de GitHub.
- Las copias y exportaciones se crean solo por acción explícita del usuario y se guardan donde él elige.
- Instalar datos de voz del idioma elegido lo hace el motor TTS del sistema a petición del usuario.

---

## Limitaciones

- Solo se admite el **BLE Heart Rate Service**; no hay ANT+ ni protocolos propios.
- **Una** banda de pulso a la vez.
- La cadencia se calcula con el **acelerómetro del teléfono**: la precisión depende de cómo se lleva el teléfono.
- El mapa necesita descargar teselas; el uso sin conexión queda limitado a la caché de teselas.
- Sin sincronización entre dispositivos ni cuentas en la nube.
- **Temperatura del aire**: el sensor de hardware es raro (los emuladores devuelven basura que se descarta),
  así que normalmente se usa Open-Meteo; se pide solo con un punto GPS preciso (hasta 50 m),
  como máximo cada 15 minutos; sin red ni GPS muestra «—».
- **Desnivel**: sin barómetro la altitud GPS es más ruidosa; pasos menores de 3 m se ignoran
  y saltos mayores de 30 m se descartan, así que en terreno llano el desnivel es cercano a cero.
- La firma de release viene de las variables de entorno `KEYSTORE_*`; sin ellas el APK de release
  no está firmado. La minificación R8 funciona en modo conservar-clases-de-la-app
  (los nombres de enum se usan en ajustes guardados).
- La exportación FIT es manual y contiene el conjunto básico de mensajes; los campos extendidos opcionales no se escriben.
- Los separadores decimales en los números siguen siendo comas en todos los idiomas
  (legibles por TTS; deliberado).
- Los cambios de idioma se aplican a la UI al recrear la actividad (inmediatamente al elegir en ajustes)
  y a la síntesis de voz al instante.

---

## TODO

Mejoras planificadas. Los puntos implementados necesitan verificación en dispositivo y tests.

---

## Desarrollo

### Estilo de código

- Kotlin, estilo oficial, indentación de 4 espacios.
- Los textos de la interfaz viven en `res/values*/strings.xml` (8 locales); las plantillas de voz son
  data classes con valores rusos por defecto y los valores localizados se construyen en `AppSettings` desde recursos.
- La lógica pesada y las matemáticas van en clases separadas sin `Context`: fáciles de probar.
- Nunca bloquear el hilo principal: operaciones de archivo en `Dispatchers.IO` o un executor dedicado.
- Los archivos JSON se escriben solo vía `atomicWrite` (temporal + fsync + renombrar).
- Los comentarios explican el «por qué», no el «qué».

### Añadir una función pequeña

1. Lógica — en una clase separada de su paquete (`workout`, `location`, `voice`, ...) con entradas puras.
2. Test — en `app/src/test/java/com/example/pulse`, JUnit 4 + `org.json`.
3. Estado — en `PulseEngine` / `WorkoutEngine` como `StateFlow` (si sobrevive a una pantalla).
4. UI — en `com.example.pulse.ui`, recogiendo con `collectAsStateWithLifecycle`.
5. Textos nuevos — añade claves a todos los `values*/strings.xml` (conjuntos de claves idénticos).

### Comandos útiles

```bash
gradlew.bat testDebugUnitTest      # pruebas
gradlew.bat lintDebug              # Android Lint
gradlew.bat assembleDebug          # APK de depuración
gradlew.bat installDebug           # compilar e instalar en un dispositivo
```

### Depuración sin hardware

Activa el modo demo (Ajustes → Acerca de → pulsa la versión 10 veces) y luego «Modo demo sin sensor»:
la banda real se desconecta y el pulso (y la cadencia sin acelerómetro) se genera por software.
Al salir del modo demo los datos se reinician y se intenta conectar el sensor guardado.

---

## Licencia

Publicado bajo la [licencia MIT](LICENSE).
