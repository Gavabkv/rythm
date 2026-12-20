# Ritm

[Русский](README.md) · [English](README.en.md) · [Español](README.es.md) · [Deutsch](README.de.md) · [日本語](README.ja.md) · [Français](README.fr.md) · [Português](README.pt.md) · [Italiano](README.it.md)

Android app for running and walking: heart rate from a Bluetooth sensor, cadence from the phone accelerometer,
GPS speed and pace, interval workouts with a voice coach and metronome, workout history with map and charts,
export to GPX and FIT.

The app is fully local: no accounts, servers, analytics or cloud sync.
All workouts, settings and recordings stay on the device.

- **Name:** Ritm
- **Package:** `com.example.pulse`
- **Version:** 1.2.1 (versionCode 4)
- **Minimum Android:** 8.0 (API 26)
- **Target Android:** 16 (API 36)
- **Interface languages:** Russian, English, Spanish, German, Japanese, French, Portuguese, Italian (Settings → Language; system language by default)

## Screenshots

| Monitor | Workouts |
|---|---|
| <img src="docs/screenshots/monitor.png" width="300" alt="Monitor"> | <img src="docs/screenshots/workouts.png" width="300" alt="Workouts"> |

| History | Settings |
|---|---|
| <img src="docs/screenshots/history.png" width="300" alt="History"> | <img src="docs/screenshots/settings.png" width="300" alt="Settings"> |

---

## Contents

- [Features](#features)
- [Screens](#screens)
- [Device requirements](#device-requirements)
- [Installation](#installation)
- [Building from source](#building-from-source)
- [Tests](#tests)
- [Quick start](#quick-start)
- [Permissions](#permissions)
- [Project structure](#project-structure)
- [Architecture](#architecture)
- [Stored data and formats](#stored-data-and-formats)
- [Technologies](#technologies)
- [Privacy](#privacy)
- [Limitations](#limitations)
- [TODO](#todo)
- [Development](#development)
- [License](#license)

---

## Features

### Sensors and measurement

- **Bluetooth LE heart-rate strap** — standard Heart Rate Service profile (`0x180D`),
  measurement (`0x2A37`). Any compatible chest strap, watch or optical sensor works.
- **Sensor search and connection** from settings, with RSSI display, scan and connect timeouts.
- **Automatic reconnect** to the last sensor at app launch, on Bluetooth enable and during a workout,
  with growing delay from 5 to 60 seconds.
- **Data staleness** guards against frozen readings: heart rate and speed hide if not updated
  for 10 seconds; a GPS fix is stale after 5 seconds.
- **Cadence without a footpod** — from the phone accelerometer: step detector, cadence as the median
  of stride (two-step) durations — robust to alternating short/long step intervals, missed and doubled
  steps; reset after 3 seconds without steps, configurable smoothing and a separate 10-second smoothed
  value for the metronome.
- **GPS speed and pace** — estimated from displacement between fixes with accuracy and Doppler speed,
  smoothing, and a standstill cut-off (below 1.8 km/h speed shows as 0).
- **Distance from the track, not from speed integration** — path is summed over displacements between
  accepted GPS points, with a noise threshold (~3 m, growing with worse accuracy) and outlier rejection.
  Pauses, U-turns and signal loss no longer add phantom metres, and the workout total matches the GPX track
  length. Without GPS (treadmill) distance still uses the saved speed.
- **GPS quality control** — recording of path and speed starts only after two consecutive accurate fixes,
  so an inaccurate start cannot spike speed or add metres. After a longer signal loss than configured,
  path and speed are not written and a new segment opens on return: unknown distance never enters the total,
  while heart rate, cadence and time continue. Coordinate jumps that cannot be reached at the current speed
  are treated as spoofing and rejected until GPS returns to a plausible place. A frozen receiver after a long
  standstill is recognised as signal recovery, not teleportation.
- **Honest track breaks** — on GPS loss the map line, history colouring and GPX/FIT break into separate
  segments instead of connecting points across unknown distance.
- **Average stride length** — path covered while cadence was known divided by the estimated step count
  (cadence × time). Hidden below 20 m or 20 steps so noise cannot produce a kilometre-long "step".
- **Maximum speed and moving average speed** — the summary shows max speed of the recording and average
  speed while moving (stops do not drag it down).
- **Air temperature** — hardware `TYPE_AMBIENT_TEMPERATURE` sensor first if present and plausible;
  otherwise current weather from Open-Meteo by an accurate GPS fix (within 50 m). Shown in the monitor
  header and written into every sample; history shows the mean.
- **Elevation gain/loss** — from the barometer (`TYPE_PRESSURE`), or GPS altitude without one.
  Steps under 3 m are ignored and jumps over 30 m are treated as sensor error, so noise does not turn
  into hundreds of gained metres.

### Monitor screen

- OpenStreetMap map (osmdroid) with current position and track. The map pans and zooms freely;
  after panning, auto-centering stops and the button at the bottom right returns to the position.
- Heart rate, cadence, speed and pace as large tiles, each hideable.
- Header: heart-rate sensor status on the left, air temperature on the right.
- Combined chart of metrics for the last minute.
- Track line width, transparency and colour settings.
- **Map dimming** (0–90%, default 35%): tiles are muted while the track line and marker stay bright.
- Keep-screen-on mode (`FLAG_KEEP_SCREEN_ON`) for long runs.
- GPS hints on the map: "Waiting for GPS…" or "GPS is off — turn on location". While accuracy is
  insufficient or coordinates are deemed unreliable, the position marker and speed are hidden.
- **Start recording button** at the bottom: immediately starts a free recording — one block, one interval
  without time limit or target. The recording opens on the Workouts tab; while running, the button
  reads "To workout".

### Workouts

- Plan list; the **Create workout plan** button is pinned at the bottom. Free recording without a plan
  starts from the monitor.
- Plan builder: a workout consists of **blocks** with a repeat count; a block consists of **intervals**.
  A compact block row; the count changes with −/+ buttons or manual input (1–99).
- An interval has a duration in seconds or lasts **until the button is pressed**.
- Interval target via chips under the "Target" label — one of:
  - **heart-rate zone** (min–max bpm);
  - **pace** (min–max per kilometre);
  - **speed** (min–max km/h);
  - **"No target"**.
- During an interval a hint is shown: "in zone", "speed up", "slow down" or
  "no data — connect the sensor" (separately for heart rate, pace and speed).
- Voice announcement of every interval start and its target, including the current value when available:
  "Warm-up. Current heart rate 162, target 130–135".
- **End-of-interval countdown** at 1 hour, 30, 10, 5 and 2 minutes, 1 minute, 30, 15, 10, 5 seconds
  and the last 4–1 seconds; at 30 seconds the next interval is also named.
- Manual **Pause / Resume**, **Finish interval** and **Finish workout** buttons.
- **Auto-pause**: stop after 5 seconds of stillness (below 0.3 m/s), resume after 2 seconds of movement
  (above 1.0 m/s). Without GPS speed, cadence is used instead, so auto-pause works without a receiver too.
- **Cadence metronome**: clicks at the target cadence of the interval with a limited rate of change.
  Click modes: "step" (one per step), "step pair" (half as often, same foot), "two tones"
  (every step, left/right feet sound different); default "step".
- Protection against accidental start: if sensor/location permissions are missing, the app warns that
  recording will be without heart rate, cadence and GPS track.
- Exit confirmation: save, exit without saving, or cancel.
- Short workouts (<500 m) ask whether to save after finishing; declining is confirmed once more.
- Recording survives process death: samples are appended to a disk journal and restored on next launch.
  The raw accelerometer log is saved with the workout for cadence diagnostics (CSV export from history).

### Voice coach

- Speech synthesis in the selected app language (Android TTS) with separate volume categories:
  cues, kilometres, other messages, metronome.
- Configurable phrases for faster, slower and praise; several variants separated by commas are picked randomly.
- Out-of-target cues with separate settings: when to speak first, repeat interval, when to add the current
  value and the target boundary. Near the boundary cues repeat faster: deviation <2% — twice as often,
  2–3% — 1.5× (percent of the nearest boundary).
- Praise for being in the zone: every 2 minutes in the target zone the coach praises and names the average.
- **Recovery announcement**: after being outside the target longer than a threshold (setting, default 40 s),
  staying back inside for a confirmation time (setting, default 10 s) makes the coach say the current value.
- **Every-kilometre announcements**: total distance, average pace, average heart rate and best-result marks,
  each toggleable. Numbers are spoken as words (in Russian with correct cases), digits in other languages.
- Handling of missing TTS voice data for the selected language: explanation and install button.

### History

- List of saved workouts with date, name, time, distance and average metrics.
- **Statistics** — a card at the top opens a summary over all recordings: total kilometres, time and workouts,
  average pace, speed, heart rate and cadence, average distance per workout. Current month and year compared
  with the previous period (distance change in percent, pace change in sec/km). Monthly and yearly tables;
  empty months are omitted.
- Detailed summary: time, distance, pace and speed, heart rate, cadence, max speed, moving average speed,
  average stride, air temperature, elevation gain and loss, kilometre splits. Map on top, metric cards below.
- **Record praise**: metrics are compared with workouts of the same type (year, then month, then week);
  the first best metric wins the praise card.
- Time in heart-rate zones (by age or manual boundaries).
- Heart-rate, cadence and speed charts with zoom by selected range.
- **Speed-coloured track**: slow parts blue, fast parts red; legend with the 5th–95th percentile range.
- **GPX export** with selectable parameters (heart rate, cadence, temperature, altitude, speed;
  coordinates and time always written) and **FIT export** (Garmin-compatible).
- **Accelerometer CSV export** of raw samples, when saved.
- **Workout summary snapshot PNG** rendered to the gallery (Android 10+: Pictures/Ritm).
- Recording deletion.

### Settings

| Section | What is configured |
| --- | --- |
| Sensors & GPS | Heart-rate sensor connection, recording rate, cadence and speed smoothing, GPS quality |
| Voice coach | Voice, interval announcements, cue frequency and details, phrases, kilometre announcements; inside — Volume |
| Language | System (auto) or one of 8 interface/voice languages |
| Heart-rate zones | Age, max heart rate formula, manual boundaries of five zones |
| Training | Cadence metronome on top, auto-pause below |
| Display | Track line (width, transparency, colour) and Map (dimming with preview) on top, monitor graphs and keep-screen-on below |
| About | Backup (full/settings-only/workouts-only; GPX export settings, workout import) on top; version, hidden demo mode, background work below |
| About | Version, hidden demo mode, background work (battery optimisation exemption) |

- **Heart-rate zones**: max HR by `205.8 − 0.685 × age`, five zones from 50–60% to 90–100%.
  Manual boundaries are validated (10 values, 30–230 bpm, monotonic).
- **GPS quality**: overall toggle; max accuracy for recording (15/25/40 m), signal-loss timeout
  (10/15/30 s), minimum plausible jump speed (30/50/80 km/h).
- **Demo mode without a sensor**: tap the version card 10 times in About to unlock a toggle that
  generates plausible heart rate (and cadence without an accelerometer) for testing without hardware.

### Reliability

- Engines live in the application scope, not a screen: workouts and sensor connection survive
  activity recreation (rotation, swiping from recents).
- **Foreground service** with `location` and `connectedDevice` types, notification and `WakeLock`
  for the workout duration. The notification updates every second and has Pause/Resume and Finish actions.
- **Disk recording journal** (`meta.json` + `samples.jsonl`) appended during the workout.
  If the process is killed, the journal becomes a normal saved recording on the next launch.
- Atomic file writes (temp file + `fsync` + rename).
- Damaged recordings are renamed to `*.json.corrupted` instead of silently disappearing.
- Backup restore validates everything first and rolls back on failure.
- **Auto-update**: on cold start (release builds) the app checks GitHub Releases; a newer version
  opens a dialog with release notes, in-app APK download with progress, then the system installer.
  A dismissed version is not offered again. Debug builds skip the check.

---

## Screens

| Screen | Purpose |
| --- | --- |
| **Monitor** | Map (free pan and centering), current heart rate, cadence, speed/pace, minute charts |
| **Workouts** | Plan list, create/edit, share a plan file, start an interval workout, target cues, finish summary |
| **History** | Global statistics, recordings: summary, splits, zones, charts, map, GPX/FIT export, gallery snapshot |
| **Settings** | Sensors, voice with volume, language, zones, training with metronome, display; backup in About |

Navigation is a four-tab bottom bar. If Bluetooth/location permissions are missing at launch,
a dialog with Allow/Later buttons is shown.

---

## Device requirements

- Android 8.0 (API 26) or newer.
- **Bluetooth LE** is required for the heart-rate strap (`required="true"` in the manifest):
  the store will not offer the app on devices without BLE; sideloading still runs, just without a sensor.
- **GPS** is optional in the manifest: without it, heart rate and cadence work, but no pace, speed,
  track or GPX/FIT export.
- **Accelerometer** — for cadence; without one, cadence is simply not calculated.
- A heart-rate strap with the Heart Rate Service profile. ANT+ and proprietary protocols are unsupported.

---

## Installation

### Ready APK

```bash
# Windows
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Linux / macOS
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then launch Ritm, grant permissions and connect the strap in **Settings → Sensors & GPS → Heart rate sensor**.

### Building in Android Studio

1. Open the project directory in Android Studio (Koala Feature Drop 2024.1.2 or newer).
2. Wait for Gradle sync — SDK 36 will be fetched automatically.
3. Run the `app` configuration on an Android 8.0+ device.

---

## Building from source

### Requirements

| Component | Version |
| --- | --- |
| JDK | 17 (required — `sourceCompatibility`/`jvmTarget` 17) |
| Android SDK Platform | 36 |
| Android Gradle Plugin | 8.5.2 |
| Gradle | 8.9 (via wrapper) |
| Kotlin | 2.0.20 |
| Compose BOM | 2024.09.02 |

### Command line

```bash
# Android SDK path: local.properties file or ANDROID_HOME variable
# local.properties is created by Android Studio automatically and is not in git

# Windows
gradlew.bat assembleDebug

# Linux / macOS
./gradlew assembleDebug
```

Ready APK: `app/build/outputs/apk/debug/app-debug.apk`.

Other useful commands:

```bash
gradlew.bat assembleRelease     # release build (R8 + shrink; signing from KEYSTORE_* env)
gradlew.bat installDebug        # build and install on a connected device
gradlew.bat clean               # clean artifacts
```

Release builds: R8 minification and resource shrinking are enabled (`app/proguard-rules.pro` does not
obfuscate app classes — enum names are used in saved settings). Signing comes from the `KEYSTORE_PATH`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` environment variables (CI secrets); without them an
unsigned APK is built. CI signs automatically when the `KEYSTORE_BASE64` secret is set.

---

## Tests

The project has 56 test files and 521 JVM tests (`app/src/test`, JUnit 4 + Robolectric) plus 8 instrumented
tests (`app/src/androidTest`). They cover logic that is easy to verify without a device: track distance,
GPS quality filter and segment breaks, step detector and smoothing, speed estimation, heart-rate parsing,
heart-rate zones, statistics and splits (including average stride and elevation), track colouring by speed,
weather format and request rules, GPX/FIT formats, the recording journal, backups, voice coach, metronome,
auto-pause, cues, settings navigation and record praise. Glue code (engines, TTS, metronome, foreground
service, BLE client, ViewModels) is additionally covered by Robolectric tests in the `glue` package;
coverage is reported by Kover (`koverXmlReport`/`koverHtmlReport`): ~80% of lines excluding UI
(~40% including UI).

```bash
# all tests
gradlew.bat testDebugUnitTest

# one class
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest"

# one test
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest.kilometerSplitFreezesAndNewKmStarts"
```

HTML report: `app/build/reports/tests/testDebugUnitTest/index.html`.

JVM tests use the real `org.json` library, so no emulator is required.

Instrumented tests (`app/src/androidTest`, JUnit4 + `androidx.test` + Compose UI test) run on an
emulator/device: `gradlew.bat connectedDebugAndroidTest`. Report:
`app/build/reports/androidTests/connected`.

---

## Quick start

1. **Install the app** and launch it.
2. **Grant permissions** in the start dialog: Bluetooth and location. Notifications can be allowed later.
3. **Connect a heart-rate strap**: Settings → Heart rate sensor → Search sensors. Make sure the strap
   is worn and wet, Bluetooth is on. Pick the device from the list.
4. **Check the monitor**: the Monitor tab. The status row shows sensor state, the map shows GPS state;
   outdoors wait a few seconds: recording starts after two consecutive accurate GPS fixes.
5. **Quick recording**: the Start recording button at the bottom of the monitor starts a free recording.
6. **Create a workout**: Workouts tab → Create workout plan at the bottom → add blocks and intervals.
7. **Start it** with Start: the app confirms if some sensors are unavailable. Follow the cues and voice.
8. **Save** the recording after finishing and open it in History: map, charts, zones, GPX/FIT export, snapshot.
9. **Make a backup**: Settings → About → Backup → Create backup.

Tip: for reliable background recording, exempt the app from battery optimisation
(Settings → About → Add to battery exemptions) and allow notifications — without them the
foreground service may be stopped by the system.

---

## Permissions

| Permission | Why |
| --- | --- |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) | Finding and connecting the strap |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (before Android 12, `maxSdkVersion=30`) | Same for older versions |
| `ACCESS_FINE_LOCATION` | GPS track, speed and pace; also needed for BLE scanning before Android 12 (`neverForLocation` for scans) |
| `ACCESS_COARSE_LOCATION` | Approximate location as a fallback |
| `POST_NOTIFICATIONS` | Persistent workout notification |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Background workout operation |
| `REQUEST_INSTALL_PACKAGES` | Installing a downloaded app update (system installer confirms) |
| `WAKE_LOCK` | Screen and process stay awake while recording |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Suggest disabling aggressive battery saving |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Saving the PNG snapshot to the gallery on older Android |
| `INTERNET`, `ACCESS_NETWORK_STATE` | OpenStreetMap tiles, Open-Meteo temperature, update checks/downloads |

Permissions are requested as needed: Bluetooth when searching for a sensor, location at the first
recording start, notifications when the workout service starts.

---

## Project structure

```
rythm/
├── app/
│   ├── build.gradle.kts              # module configuration, dependencies
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # permissions, activity, service, FileProvider
│       │   ├── res/values*/strings.xml  # UI strings in ru/en/es/de/ja/fr/pt/it
│       │   └── java/com/example/pulse/
│       │       ├── MainActivity.kt        # entry point, osmdroid setup, locale wrapping
│       │       ├── PulseApplication.kt    # engine singletons
│       │       ├── PulseEngine.kt         # heart rate, cadence, GPS, charts, demo
│       │       ├── WorkoutEngine.kt       # interval workout state machine, recording
│       │       ├── PulseViewModel.kt      # monitor/settings state
│       │       ├── WorkoutsViewModel.kt   # plan list, launch, backups
│       │       ├── HistoryViewModel.kt    # history, GPX/FIT export
│       │       ├── ble/                   # BLE client, Heart Rate parser, models
│       │       ├── cadence/               # step detector, tracker, smoothing
│       │       ├── location/              # GPS speed, displacement estimator, smoothing
│       │       ├── weather/               # current temperature from Open-Meteo
│       │       ├── workout/               # plans, statistics, recording, zones, export
│       │       ├── voice/                 # TTS, cue logic, kilometre announcements
│       │       ├── backup/                # ZIP backup format and manager
│       │       ├── update/                # GitHub Releases check and APK download
│       │       ├── service/               # workout foreground service
│       │       ├── settings/              # SharedPreferences and settings, app language
│       │       └── ui/                    # Compose screens, map, charts, theme
│       └── test/java/com/example/pulse/   # JVM tests incl. Robolectric glue tests
├── gradle/wrapper/                       # Gradle 8.9
├── build.gradle.kts                     # plugin versions
├── settings.gradle.kts                  # rootProject.name = "Pulse"
└── gradlew, gradlew.bat
```

---

## Architecture

- **One module** `:app`, no library modules, DI frameworks or navigation libraries.
- **Application-scoped engines** (`PulseEngine`, `WorkoutEngine`) are created lazily in
  `PulseApplication` and hold state in `StateFlow`. Screens reach them via ViewModels, so recording
  is not interrupted by UI recreation.
- **ViewModels** are thin adapters: they collect Flows, handle user actions, coordinate export/backups.
- **Compose UI** with no XML layouts: navigation is a `when` on the selected tab, screen state survives
  via `rememberSaveable` / `SaveableStateHolder`.
- **Storage** — no Room or databases: `SharedPreferences` for settings, JSON files in the internal
  directory for plans and recordings.
- **Pure logic is extracted into Android-free classes** (`SpeedSmoother`, `CadenceSmoother`, `StepDetector`,
  `WorkoutStats`, `HrZones`, `GpxExport`, `FitExport`, `AutoPauseLogic`, `IntervalCountdownLogic`,
  `VoiceCoachLogic`, `InZonePraiseLogic`, `GoalRecoveryLogic`, `CadenceMetronomeLogic`,
  `KilometerAnnouncement`), covered by plain JVM tests. Localised phrase templates are passed in as
  data-class parameters with Russian defaults, so defaults keep working in tests.

---

## Stored data and formats

All data lives in the app internal directory (`filesDir`) and is never sent anywhere.

### Workout recordings

`filesDir/recordings/workout_<yyyyMMdd_HHmmss_SSS>.json`:

```json
{
  "workout": "Интервальная тренировка",
  "startedAt": 1730000000000,
  "finishedAt": 1730001800000,
  "periodMs": 1000,
  "samples": [
    { "t": 0, "hr": 96, "lat": 55.75, "lon": 37.62, "speedKmh": 9.4, "cadence": 164,
      "tempC": 18.5, "altM": 156.2, "ts": 1730000000000 }
  ]
}
```

- `t` — milliseconds from workout start;
- `hr` — bpm; `cadence` — steps/min; `speedKmh` — km/h; `ts` — absolute sample time;
- `tempC` — air temperature, °C: phone sensor, or Open-Meteo by GPS (once at the first accurate fix,
  then every 15 minutes);
- `altM` — altitude, m: barometer, or GPS altitude without one;
- `lat`/`lon` — coordinates (with GPS);
- missing fields are omitted, not written as `null`; older recordings without `cadence`/`tempC` still read.

Next to a recording lies `<name>.accel.csv` — raw accelerometer samples (~50 Hz) for cadence diagnostics.
It is not part of backups; a recording without it stays fully functional.

### Unfinished workout journal

`filesDir/recordings/pending/<startedAtMillis>/`: `meta.json`, `samples.jsonl` (appended per sample,
with periodic `fsync`), `accel.csv`. On launch these become regular recordings; empty ones are deleted,
corrupt ones are renamed to `*.json.corrupted`.

### Workout plans

`filesDir/workouts.json` — a JSON array of workouts with blocks and intervals.
Goal types: `hr` (bpm min/max), `pace` (sec/km min/max), `speed` (km/h min/max).
An interval without `durationSeconds` lasts until the button is pressed. Imported plans are validated
semantically (non-empty blocks/intervals, repeat 1..99, finite ordered goal ranges) and rejected otherwise.
A demo plan is created on first launch.

### Backup

Created via the system save dialog; three kinds: full, settings-only, workouts-only.
The ZIP contains `manifest.json`, `settings.json`, `workouts.json` and `recordings/*.json`.
Composition is detected from the files present, not only the `scope` field. Restore validates all JSON
first, replaces plans/settings if present, adds history recordings (skipping same-name files) and rolls
back on failure. Safety limits: at most 5000 entries and 128 MB unpacked, per-entry caps
(manifest 64 KB, settings 1 MB, plans 16 MB, recording 32 MB), no absolute paths, `..` or backslashes.
Restore is blocked while a workout is running.

### Export

- **GPX 1.1** — only with coordinates. Coordinates and time always written; heart rate (`gpxtpx:hr`),
  cadence (`gpxtpx:cad`, in rpm), temperature (`gpxtpx:atemp`), altitude (`ele`) and speed
  (`gpxtpx:spd`, m/s) are toggled in Settings → About → Backup → GPX export.
- **FIT** — binary file with a valid header (`.FIT` signature, CRC) and the basic message set:
  `file_id`, start/stop events, `record` per sample (strictly increasing timestamps), `lap` and `session`.
- **CSV** — raw accelerometer samples, when saved (~5–6 MB per hour).
- **Workout plan (JSON)** — Share button in the workout list; imported via Settings → About → Backup.
- **PNG** — summary snapshot saved to the gallery via `MediaStore` (Android 10+: Pictures/Ritm).

Export files are written to `cacheDir/exports/` with sanitised names and shared via `FileProvider`.

### Update checks

On cold start (release builds only) the app queries `api.github.com/repos/Gavabkv/rythm/releases/latest`,
compares the tag with the installed version and, if newer and not previously dismissed, offers an in-app
download of the release APK followed by the system installer.

---

## Technologies

- **Kotlin 2.0.20**, JDK 17, Gradle 8.9, AGP 8.5.2.
- **Jetpack Compose** + Material 3 (`compose-bom 2024.09.02`), `material-icons-extended`.
- **AndroidX**: `core-ktx`, `activity-compose`, `lifecycle-viewmodel-compose`,
  `lifecycle-runtime-compose`.
- **Coroutines / Flow**: `StateFlow` for state, `SupervisorJob` for engines.
- **osmdroid 6.1.20** — OpenStreetMap map; tiles cached in `cacheDir`.
- **Bluetooth LE / GATT** — heart-rate strap.
- **SensorManager** — accelerometer cadence, barometer elevation, air temperature.
- **HttpURLConnection + org.json** — Open-Meteo temperature and GitHub release checks.
- **LocationManager (GPS)** — speed, pace, track.
- **TextToSpeech** in the selected app language — voice coach.
- **SoundPool** — cadence metronome.
- **SharedPreferences + org.json** — settings and data; no Room, Retrofit or Firebase.

---

## Privacy

- No registration, accounts, analytics, ads or tracking.
- Workout data, settings and recordings never leave the device; the network is used only for
  OpenStreetMap tiles, Open-Meteo temperature (coordinates rounded to ~11 m, no identifiers),
  and GitHub release update checks/downloads.
- Backups and exports are created only by explicit user action, saved where the user picks.
- Installing voice data for the selected language is done by the system TTS engine at your request.

---

## Limitations

- Only the **BLE Heart Rate Service** is supported; no ANT+ or proprietary protocols.
- **One** heart-rate strap at a time.
- Cadence is computed from the **phone accelerometer**: accuracy depends on how the phone is carried.
- The map needs tile downloads; offline use is limited to the cached tiles.
- No cross-device sync or cloud accounts.
- **Air temperature**: the hardware sensor is rare (emulators return junk that is discarded),
  so Open-Meteo is usually used; it is requested only on an accurate GPS fix (within 50 m),
  at most every 15 minutes; without network/GPS it shows "—".
- **Elevation**: without a barometer, GPS altitude is noisier; steps under 3 m are ignored and
  jumps over 30 m discarded, so flat runs show near-zero gain rather than exact values.
- Release signing comes from `KEYSTORE_*` environment variables; without them the release APK is unsigned.
  R8 minification runs in keep-app-classes mode (enum names are used in saved settings).
- FIT export is hand-written with the basic message set; extended optional fields are not written.
- Decimal separators in numbers stay commas in all languages (readable by TTS; deliberate).
- Language changes apply to the UI on the next activity recreation (immediately when picked in settings)
  and to TTS synthesis right away.

---

## TODO

Planned improvements. Items marked as implemented need on-device verification and tests.

---

## Development

### Code style

- Kotlin, official style, 4-space indent.
- User-facing strings live in `res/values*/strings.xml` (8 locales); voice templates are
  data classes with Russian defaults, localised values built in `AppSettings` from resources.
- Heavy logic and maths go into separate classes without `Context` — easy to test.
- Never block the main thread: file operations on `Dispatchers.IO` or a dedicated executor.
- JSON files are written only via `atomicWrite` (temp file + fsync + rename).
- Comments explain "why", not "what".

### Adding a small feature

1. Logic — into a separate class in its package (`workout`, `location`, `voice`, ...) with pure inputs.
2. Test — in `app/src/test/java/com/example/pulse`, JUnit 4 + `org.json`.
3. State — in `PulseEngine` / `WorkoutEngine` as `StateFlow` (if it outlives a screen).
4. UI — in `com.example.pulse.ui`, collecting via `collectAsStateWithLifecycle`.
5. New strings — add keys to all `values*/strings.xml` files (keep key sets identical).

### Useful commands

```bash
gradlew.bat testDebugUnitTest      # tests
gradlew.bat lintDebug              # Android Lint
gradlew.bat assembleDebug          # debug APK
gradlew.bat installDebug           # build and install on a device
```

### Debugging without hardware

Enable demo mode (Settings → About → tap the version 10 times), then "Demo mode without a sensor":
the real strap is disconnected and heart rate (and cadence without an accelerometer) are generated.
Exiting demo mode resets data and tries to reconnect the saved sensor.

---

## License

Released under the [MIT License](LICENSE).
