# Rhythmus

[Русский](README.md) · [English](README.en.md) · [Español](README.es.md) · [Deutsch](README.de.md) · [日本語](README.ja.md) · [Français](README.fr.md) · [Português](README.pt.md) · [Italiano](README.it.md)

Android-App für Laufen und Gehen: Puls per Bluetooth-Sensor, Schrittfrequenz über den Beschleunigungssensor des Telefons,
GPS-Tempo und Pace, Intervalltrainings mit Sprachcoach und Metronom, Trainingshistorie mit Karte und Diagrammen,
Export als GPX und FIT.

Die App ist vollständig lokal: keine Konten, Server, Analysen oder Cloud-Synchronisierung.
Alle Trainings, Einstellungen und Aufzeichnungen bleiben auf dem Gerät.

- **Name:** Rhythmus
- **Paket:** `com.example.pulse`
- **Version:** 1.2.2 (versionCode 5)
- **Mindest-Android:** 8.0 (API 26)
- **Ziel-Android:** 16 (API 36)
- **Oberflächensprachen:** Russisch, Englisch, Spanisch, Deutsch, Japanisch, Französisch, Portugiesisch, Italienisch (Einstellungen → Sprache; standardmäßig Systemsprache)

## Screenshots

| Monitor | Trainings |
|---|---|
| <img src="docs/screenshots/monitor.png" width="300" alt="Monitor"> | <img src="docs/screenshots/workouts.png" width="300" alt="Trainings"> |

| Verlauf | Einstellungen |
|---|---|
| <img src="docs/screenshots/history.png" width="300" alt="Verlauf"> | <img src="docs/screenshots/settings.png" width="300" alt="Einstellungen"> |

---

## Inhalt

- [Funktionen](#funktionen)
- [Bildschirme](#bildschirme)
- [Gerätevoraussetzungen](#gerätevoraussetzungen)
- [Installation](#installation)
- [Aus dem Quellcode bauen](#aus-dem-quellcode-bauen)
- [Tests](#tests)
- [Schnellstart](#schnellstart)
- [Berechtigungen](#berechtigungen)
- [Projektstruktur](#projektstruktur)
- [Architektur](#architektur)
- [Gespeicherte Daten und Formate](#gespeicherte-daten-und-formate)
- [Technologien](#technologien)
- [Datenschutz](#datenschutz)
- [Einschränkungen](#einschränkungen)
- [TODO](#todo)
- [Entwicklung](#entwicklung)
- [Lizenz](#lizenz)

---

## Funktionen

### Sensoren und Messung

- **Bluetooth-LE-Pulsgurt** — Standardprofil Heart Rate Service (`0x180D`),
  Messung (`0x2A37`). Funktioniert mit jedem kompatiblen Brustgurt, jeder Uhr und jedem optischen Sensor.
- **Sensorsuche und -verbindung** aus den Einstellungen, mit RSSI-Anzeige, Scan- und Verbindungs-Timeouts.
- **Automatische Wiederverbindung** zum letzten Sensor beim App-Start, bei Bluetooth-Aktivierung und
  während des Trainings, mit ansteigender Wartezeit von 5 bis 60 Sekunden.
- **Veraltete Daten** schützen vor eingefrorenen Werten: Puls und Tempo verschwinden, wenn sie
  10 Sekunden lang nicht aktualisiert wurden; ein GPS-Fix gilt nach 5 Sekunden als veraltet.
- **Schrittfrequenz ohne Footpod** — über den Beschleunigungssensor des Telefons: Schrittzähler,
  Schrittfrequenz als Median der Schrittweiten-Dauern (zwei Schritte) — robust gegen alternierende
  kurze/lange Intervalle, verpasste und doppelte Schritte; Rücksetzung nach 3 Sekunden ohne Schritte,
  einstellbare Glättung und ein separates 10-Sekunden-Mittel für das Metronom.
- **GPS-Tempo und Pace** — Schätzung aus der Verschiebung zwischen Fixes mit Genauigkeit und
  Doppler-Geschwindigkeit, Glättung und Stillstand-Abschneidung (unter 1,8 km/h wird Tempo als 0 gezeigt).
- **Distanz aus der Strecke statt Geschwindigkeitsintegral** — der Weg wird aus Verschiebungen zwischen
  angenommenen GPS-Punkten summiert, mit Rauschschwelle (~3 m, wachsend bei schlechterer Genauigkeit)
  und Ausreißer-Verwerfung. Pausen, Wendepunkte und Signalverlust erzeugen keine Phantommeter mehr,
  und die Gesamtstrecke stimmt mit der GPX-Streckenlänge überein. Ohne GPS (Laufband) bleibt die
  Berechnung über die gespeicherte Geschwindigkeit.
- **GPS-Qualitätskontrolle** — Weg- und Tempoaufzeichnung startet erst nach zwei aufeinanderfolgenden
  genauen Fixes. Nach längerem Signalverlust als eingestellt werden Weg und Tempo nicht geschrieben
  und ein neuer Abschnitt beginnt bei Rückkehr des Signals: unbekannte Distanz landet nie in der Summe.
  Sprünge, die mit aktueller Geschwindigkeit unerreichbar sind, gelten als Manipulation und werden
  verworfen, bis GPS an einen plausiblen Ort zurückkehrt. Ein eingefrorener Empfänger nach langem
  Stillstand gilt als Signalwiederkehr, nicht als Teleport.
- **Ehrliche Streckenbrüche** — bei GPS-Verlust reißen Karte, Historien-Färbung und GPX/FIT in
  separate Abschnitte, statt Punkte über unbekannte Distanz zu verbinden.
- **Mittlere Schrittlänge** — Strecke bei bekannter Schrittfrequenz geteilt durch die geschätzte
  Schrittanzahl. Unter 20 m oder 20 Schritten ausgeblendet, damit Rauschen keinen Kilometer-„Schritt" ergibt.
- **Maximaltempo und bewegtes Mitteltempo** — die Zusammenfassung zeigt Maximaltempo und
  Durchschnittstempo bei Bewegung (Stillstände ziehen es nicht herunter).
- **Lufttemperatur** — Hardware-Sensor `TYPE_AMBIENT_TEMPERATURE` zuerst, wenn vorhanden und plausibel;
  sonst aktuelles Wetter von Open-Meteo per genauem GPS-Fix (bis 50 m). Wird in der Monitor-Kopfzeile
  gezeigt, in jeden Messwert geschrieben und im Verlauf als Mittelwert angezeigt.
- **Höhenmeter** — per Barometer (`TYPE_PRESSURE`) oder GPS-Höhe. Schritte unter 3 m werden ignoriert,
  Sprünge über 30 m als Sensorfehler verworfen.

### Monitor-Bildschirm

- OpenStreetMap-Karte (osmdroid) mit aktueller Position und Strecke. Die Karte lässt sich frei schwenken
  und zoomen; nach dem Schwenken stoppt die Autozentrierung, ein Button unten rechts führt zurück.
- Puls, Schrittfrequenz, Tempo und Pace als große Kacheln, jede ausblendbar.
- Kopfzeile: links Sensorstatus, rechts Lufttemperatur.
- Kombiniertes Diagramm der Messwerte der letzten Minute.
- Linienstärke, Transparenz und Farbe der Strecke einstellbar.
- **Karten-Abdunkelung** (0–90 %, Standard 35 %): Kacheln werden gedämpft, Strecke und Marker bleiben hell.
- Dauer-An-Display-Modus (`FLAG_KEEP_SCREEN_ON`) für lange Läufe.
- GPS-Hinweise auf der Karte: „Warte auf GPS…" oder „GPS ist aus — Standort aktivieren".
  Bei ungenauen oder unglaubwürdigen Koordinaten werden Marker und Tempo ausgeblendet.
- **Button „Aufzeichnung starten"** unten: startet sofort eine freie Aufzeichnung — ein Block, ein Intervall
  ohne Zeitlimit und ohne Ziel.

### Trainings

- Planliste; der Button **„Trainingsplan erstellen"** ist unten fixiert.
- Plan-Builder: ein Training besteht aus **Blöcken** mit Wiederholungsanzahl; ein Block aus **Intervallen**.
- Ein Intervall hat eine Dauer in Sekunden oder läuft **bis zum Tastendruck**.
- Intervallziel über Chips unter dem Label „Ziel":
  - **Pulsbereich** (Min–Max bpm);
  - **Pace** (Min–Max pro Kilometer);
  - **Tempo** (Min–Max km/h);
  - **„Ohne Ziel"**.
- Während des Intervalls erscheint ein Hinweis: „in der Zone", „schneller", „langsamer" oder
  „keine Daten — Sensor verbinden" (getrennt für Puls, Pace und Tempo).
- Sprachansage jedes Intervallstarts und seines Ziels inklusive aktuellem Wert, falls verfügbar:
  „Aufwärmen. Aktueller Puls 162, Ziel 130–135".
- **End-Countdown** bei 1 Stunde, 30, 10, 5 und 2 Minuten, 1 Minute, 30, 15, 10, 5 Sekunden
  und den letzten 4–1 Sekunden; bei 30 Sekunden wird auch das nächste Intervall genannt.
- Manuelle Buttons „Pause / Weiter", „Intervall beenden" und „Training beenden".
- **Auto-Pause**: Stopp nach 5 Sekunden Stillstand (unter 0,3 m/s), Weiter nach 2 Sekunden Bewegung
  (über 1,0 m/s). Ohne GPS-Tempo wird die Schrittfrequenz verwendet.
- **Schrittfrequenz-Metronom**: Klicks im Zielrhythmus des Intervalls mit begrenzter Tempoänderung.
  Modi: „Schritt", „Schrittpaar" und „zwei Klänge"; Standard „Schritt".
- Schutz vor versehentlichem Start: fehlen Sensor-/Standortrechte, warnt die App, dass die
  Aufzeichnung ohne Puls, Schrittfrequenz und GPS-Strecke läuft.
- Bestätigung beim Verlassen und beim Verwerfen kurzer Aufzeichnungen (<500 m).
- Die Aufzeichnung überlebt Prozess-Tod: Messwerte werden in ein Platten-Journal geschrieben
  und beim nächsten Start wiederhergestellt.

### Sprachcoach

- Sprachausgabe in der gewählten App-Sprache (Android-TTS) mit getrennten Lautstärke-Kategorien:
  Hinweise, Kilometer, übrige Nachrichten, Metronom.
- Einstellbare Sätze für schneller, langsamer und Lob; mehrere Varianten per Komma getrennt, zufällig gewählt.
- Hinweise außerhalb des Ziels mit getrennten Einstellungen (erster Hinweis, Wiederholung,
  aktueller Wert, Zielgrenze). Nahe der Zielgrenze wiederholen sich Hinweise öfter:
  Abweichung <2 % doppelt so oft, 2–3 % anderthalbmal (Prozent der nächsten Grenze).
- Lob fürs Halten der Zone: alle 2 Minuten in der Zielzone lobt der Coach und nennt den Mittelwert.
- **Rückkehr-Ansage**: nach längerer Zeit außerhalb des Ziels (Einstellung, Standard 40 s) und
  Bestätigung in der Zone (Einstellung, Standard 10 s) sagt der Coach den aktuellen Wert.
- **Ansagen bei jedem Kilometer**: Gesamtdistanz, Durchschnittspace, Durchschnittspuls und
  Bestleistungen, jede einzeln schaltbar. Zahlen werden auf Russisch als Worte gesprochen,
  in anderen Sprachen als Ziffern.
- Fehlende Sprachdaten der gewählten Sprache werden erklärt, mit Installations-Button.

### Verlauf

- Liste gespeicherter Trainings mit Datum, Name, Zeit, Distanz und Durchschnittswerten.
- **Statistik** — Karte oben öffnet die Gesamtsumme: Kilometer, Zeit und Trainings gesamt,
  Durchschnittspace, -tempo, -puls und -schrittfrequenz; aktueller Monat und Jahr im Vergleich zum Vorzeitraum.
- Detailzusammenfassung: Zeit, Distanz, Pace und Tempo, Puls, Schrittfrequenz, Maximaltempo,
  Bewegungstempo, Schrittlänge, Lufttemperatur, Höhenmeter, Kilometer-Splits.
- **Rekord-Lob**: Vergleich mit Trainings gleichen Typs (Jahr, dann Monat, dann Woche).
- Zeit in Pulsbereichen.
- Puls-, Schrittfrequenz- und Tempo-Diagramme mit Zoom per Auswahl.
- **Strecke nach Tempo gefärbt** (langsam blau, schnell rot; 5.–95. Perzentil).
- **GPX-Export** mit wählbaren Parametern und **FIT-Export** (Garmin-kompatibel).
- **CSV-Export** der Rohdaten des Beschleunigungssensors, wenn gespeichert.
- **PNG-Snapshot** der Zusammenfassung in die Galerie (ab Android 10: Bilder/Rhythmus).
- Aufzeichnung löschen.

### Einstellungen

| Bereich | Was eingestellt wird |
| --- | --- |
| Sensoren & GPS | Pulsensor-Verbindung, Aufzeichnungsrate, Glättung von Schrittfrequenz und Tempo, GPS-Qualität |
| Sprachcoach | Stimme, Intervall-Ansagen, Hinweisfrequenz und -details, Sätze, Kilometer-Ansagen; darin — „Lautstärke" |
| Sprache | System (auto) oder eine von 8 Oberflächen-/Sprachcoach-Sprachen |
| Pulsbereiche | Alter, Maximalpuls-Formel, manuelle Grenzen der fünf Zonen |
| Training | Oben — „Schrittfrequenz-Metronom" (Ein/Aus, maximaler Schritt), unten — Auto-Pause |
| Anzeige | Oben — „Streckenlinie" (Breite, Transparenz, Farbe) und „Karte" (Abdunkelung mit Vorschau), unten — Monitor-Diagramme und Dauer-An |
| Info | Oben — „Sicherung" (vollständig/nur Einstellungen/nur Trainings; Wiederherstellung mit automatischer Erkennung, GPX-Export-Einstellungen, Trainings-Import); unten — Version, versteckter Demo-Modus, Hintergrundarbeit |

- **Pulsbereiche**: Maximalpuls nach `205,8 − 0,685 × Alter`, fünf Zonen von 50–60 % bis 90–100 %.
- **GPS-Qualität**: Gesamtschalter; Genauigkeit (15/25/40 m), Signalverlust-Timeout (10/15/30 s),
  minimale plausible Sprunggeschwindigkeit (30/50/80 km/h).
- **Demo-Modus ohne Sensor**: Tippe 10-mal auf die Versionskarte in Info, um plausiblen Puls
  (und Schrittfrequenz ohne Beschleunigungssensor) zum Testen ohne Hardware freizuschalten.

### Zuverlässigkeit

- Die Engines leben im App-Scope, nicht im Bildschirm-Scope: Training und Sensorverbindung überleben
  Activity-Neuerstellung (Rotation, Wischen aus den Zuletzt-Verwendeten).
- **Foreground-Dienst** mit Typen `location` und `connectedDevice`, Benachrichtigung und `WakeLock`
  während des Trainings; die Benachrichtigung aktualisiert sich jede Sekunde mit Pause-/Beenden-Buttons.
- **Platten-Journal** (`meta.json` + `samples.jsonl`), zeilenweise während des Trainings geschrieben.
  Wird der Prozess getötet, wird das Journal beim nächsten Start zu einer normalen Aufzeichnung.
- Atomare Dateischreibvorgänge (Temp-Datei + `fsync` + Umbenennen).
- Beschädigte Aufzeichnungen werden zu `*.json.corrupted` umbenannt statt still zu verschwinden.
- Die Sicherungs-Wiederherstellung validiert zuerst alle Daten und rollt bei Fehler zurück.
- **Automatische Updates**: beim Kaltstart (Release-Builds) prüft die App GitHub Releases;
  eine neuere, nicht verworfene Version bietet In-App-APK-Download mit Fortschritt und danach
  den System-Installer. Debug-Builds überspringen die Prüfung.

---

## Bildschirme

| Bildschirm | Zweck |
| --- | --- |
| **Monitor** | Karte (freies Schwenken und Zentrieren), aktueller Puls, Schrittfrequenz, Tempo/Pace, Minuten-Diagramme |
| **Trainings** | Planliste, Erstellen und Bearbeiten, Plan als Datei teilen, Intervalltraining starten, Zielhinweise, Abschlusszusammenfassung |
| **Verlauf** | Gesamtstatistik (gesamt, Monat, Jahr, Periodenvergleich), Aufzeichnungen: Zusammenfassung, Splits, Zonen, Diagramme, Karte, GPX/FIT-Export, Galerie-Snapshot |
| **Einstellungen** | Sensoren, Stimme mit Lautstärke, Sprache, Zonen, Training mit Metronom, Anzeige; in Info — Sicherung und Hintergrundarbeit |

Die Navigation ist eine Bottom-Bar mit vier Tabs. Ohne Bluetooth-/Standortrechte zeigt die App
beim Start einen Dialog mit Erlauben/Später.

---

## Gerätevoraussetzungen

- Android 8.0 (API 26) oder neuer.
- **Bluetooth LE** wird für den Pulsgurt benötigt (`required="true"` im Manifest): Der Store bietet
  die App auf Geräten ohne BLE nicht an; bei manueller APK-Installation startet sie trotzdem,
  nur der Sensor lässt sich nicht verbinden.
- **GPS** ist im Manifest optional: Ohne GPS funktionieren Puls und Schrittfrequenz, aber es gibt
  keine Pace, kein Tempo, keine Strecke und keinen GPX/FIT-Export.
- **Beschleunigungssensor** — für die Schrittfrequenz; ohne ihn wird sie einfach nicht berechnet.
- Pulsgurt mit Heart-Rate-Service-Profil. ANT+ und herstellereigene Protokolle werden nicht unterstützt.

---

## Installation

### Fertige APK

```bash
# Windows
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Linux / macOS
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Starte dann „Rhythmus" vom Homescreen, erteile die Rechte und verbinde den Pulsgurt in
**Einstellungen → Sensoren & GPS → Pulssensor**.

### Bauen in Android Studio

1. Öffne das Projektverzeichnis in Android Studio (Koala Feature Drop 2024.1.2 oder neuer).
2. Warte auf die Gradle-Synchronisierung — SDK 36 wird automatisch geladen.
3. Starte die Konfiguration `app` auf einem Gerät mit Android 8.0+.

---

## Aus dem Quellcode bauen

### Voraussetzungen

| Komponente | Version |
| --- | --- |
| JDK | 17 (Pflicht — `sourceCompatibility`/`jvmTarget` 17) |
| Android SDK Platform | 36 |
| Android Gradle Plugin | 8.5.2 |
| Gradle | 8.9 (per Wrapper) |
| Kotlin | 2.0.20 |
| Compose BOM | 2024.09.02 |

### Kommandozeile

```bash
# Android-SDK-Pfad: local.properties oder Variable ANDROID_HOME
# local.properties wird von Android Studio automatisch erstellt und ist nicht in git

# Windows
gradlew.bat assembleDebug

# Linux / macOS
./gradlew assembleDebug
```

Fertige APK: `app/build/outputs/apk/debug/app-debug.apk`.

Weitere nützliche Befehle:

```bash
gradlew.bat assembleRelease     # Release-Build (R8 + Shrink; Signatur aus KEYSTORE_*-Env)
gradlew.bat installDebug        # bauen und auf verbundenem Gerät installieren
gradlew.bat clean               # Artefakte bereinigen
```

Release-Builds: R8-Minifizierung und Resource-Shrinking sind aktiv (`app/proguard-rules.pro`
obfuskiert keine App-Klassen — Enum-Namen werden in gespeicherten Einstellungen verwendet).
Die Signatur kommt aus den Umgebungsvariablen `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
`KEY_PASSWORD` (in CI aus Repository-Secrets); ohne sie entsteht eine unsignierte APK.
CI signiert automatisch, wenn das Secret `KEYSTORE_BASE64` gesetzt ist.

---

## Tests

Das Projekt hat 56 Testdateien und 521 JVM-Tests (`app/src/test`, JUnit 4 + Robolectric)
plus 8 instrumentierte Tests (`app/src/androidTest`). Sie decken Logik ab, die sich ohne Gerät
prüfen lässt: Streckendistanz, GPS-Qualitätsfilter und Abschnittsbrüche, Schrittzähler und Glättung,
Temposchätzung, Puls-Parser, Pulsbereiche, Statistik und Splits (inkl. Schrittlänge und Höhenmeter),
Streckenfärbung nach Tempo, Wetterformat und -regeln, GPX/FIT-Formate, Aufzeichnungs-Journal,
Sicherungen, Sprachcoach-, Metronom-, Auto-Pause-, Hinweis-Logik, Einstellungsnavigation und Rekordwahl.
Glue-Code (Engines, TTS, Metronom, Foreground-Dienst, BLE-Client, ViewModels) ist zusätzlich per
Robolectric-Tests im Paket `glue` abgedeckt; die Abdeckung meldet Kover
(`koverXmlReport`/`koverHtmlReport`): ~80 % der Zeilen ohne UI (~40 % mit UI).

```bash
# alle Tests
gradlew.bat testDebugUnitTest

# eine Klasse
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest"

# ein Test
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest.kilometerSplitFreezesAndNewKmStarts"
```

HTML-Bericht: `app/build/reports/tests/testDebugUnitTest/index.html`.

JVM-Tests nutzen die echte `org.json`-Bibliothek und brauchen keinen Emulator.

Instrumentierte Tests (`app/src/androidTest`, JUnit4 + `androidx.test` + Compose-UI-Test) laufen auf
Emulator/Gerät: `gradlew.bat connectedDebugAndroidTest`. Bericht:
`app/build/reports/androidTests/connected`.

---

## Schnellstart

1. **App installieren** und starten.
2. **Rechte erteilen** im Startdialog: Bluetooth und Standort. Benachrichtigungen gehen auch später.
3. **Pulsgurt verbinden**: Einstellungen → Pulssensor → Sensoren suchen. Stelle sicher, dass der Gurt
  angelegt und angefeuchtet ist und Bluetooth an ist. Wähle das Gerät aus der Liste.
4. **Monitor prüfen**: Tab Monitor. Die Statuszeile zeigt den Sensorstatus, die Karte den GPS-Status;
  draußen ein paar Sekunden warten: Die Aufzeichnung startet nach zwei aufeinanderfolgenden genauen GPS-Fixes.
5. **Schnellaufzeichnung**: Der Button „Aufzeichnung starten" unten im Monitor startet eine freie Aufnahme.
6. **Training erstellen**: Tab Trainings → „Trainingsplan erstellen" unten → Blöcke und Intervalle hinzufügen.
7. **Starten** mit Start: Die App bestätigt, wenn Sensoren fehlen. Folge den Hinweisen und der Stimme.
8. **Speichern** nach dem Finish und in Verlauf öffnen: Karte, Diagramme, Zonen, GPX/FIT-Export, Snapshot.
9. **Backup erstellen**: Einstellungen → Info → Sicherung → „Backup erstellen".

Tipp: Für zuverlässige Hintergrundaufzeichnung nimm die App von der Batterieoptimierung aus
(Einstellungen → Info → „Zu Batterie-Ausnahmen hinzufügen") und erlaube Benachrichtigungen —
sonst kann das System den Foreground-Dienst stoppen.

---

## Berechtigungen

| Berechtigung | Wofür |
| --- | --- |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) | Sensoren finden und verbinden |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (vor Android 12, `maxSdkVersion=30`) | Dasselbe für ältere Versionen |
| `ACCESS_FINE_LOCATION` | GPS-Strecke, Tempo und Pace; vor Android 12 auch für BLE-Scan nötig (`neverForLocation`) |
| `ACCESS_COARSE_LOCATION` | Grober Standort als Ausweichoption |
| `POST_NOTIFICATIONS` | Permanente Trainingsbenachrichtigung |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Hintergrundbetrieb des Trainings |
| `REQUEST_INSTALL_PACKAGES` | Heruntergeladene App-Updates installieren (System-Installer bestätigt) |
| `WAKE_LOCK` | Bildschirm und Prozess bleiben während der Aufzeichnung wach |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Aggressives Batteriesparen abschalten vorschlagen |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | PNG-Snapshot in Galerie auf alten Android-Versionen |
| `INTERNET`, `ACCESS_NETWORK_STATE` | OpenStreetMap-Kacheln, Open-Meteo-Temperatur, Update-Prüfung/-Download |

Rechte werden bei Bedarf angefragt: Bluetooth bei der Sensorsuche, Standort beim ersten
Aufzeichnungstart, Benachrichtigungen beim Start des Trainingsdienstes.

---

## Projektstruktur

```
rythm/
├── app/
│   ├── build.gradle.kts              # Modulkonfiguration, Abhängigkeiten
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Berechtigungen, Aktivität, Dienst, FileProvider
│       │   ├── res/values*/strings.xml  # UI-Texte in ru/en/es/de/ja/fr/pt/it
│       │   └── java/com/example/pulse/
│       │       ├── MainActivity.kt        # Einstieg, osmdroid-Konfiguration, Locale-Umschließung
│       │       ├── PulseApplication.kt    # Engine-Singletons
│       │       ├── PulseEngine.kt         # Puls, Schrittfrequenz, GPS, Diagramme, Demo
│       │       ├── WorkoutEngine.kt       # Intervall-FSM, Aufzeichnung
│       │       ├── PulseViewModel.kt      # Monitor-/Einstellungszustand
│       │       ├── WorkoutsViewModel.kt   # Planliste, Start, Sicherungen
│       │       ├── HistoryViewModel.kt    # Verlauf, GPX/FIT-Export
│       │       ├── ble/                   # BLE-Client, Heart-Rate-Parser, Modelle
│       │       ├── cadence/               # Schrittzähler, Tracker, Glättung
│       │       ├── location/              # GPS-Tempo, Verschiebungsschätzer, Glättung
│       │       ├── weather/               # aktuelle Temperatur von Open-Meteo
│       │       ├── workout/               # Pläne, Statistik, Aufzeichnung, Zonen, Export
│       │       ├── voice/                 # TTS, Hinweis-Logik, Kilometer-Ansagen
│       │       ├── backup/                # ZIP-Sicherungsformat und -Manager
│       │       ├── update/                # GitHub-Releases-Prüfung und APK-Download
│       │       ├── service/               # Trainings-Foreground-Dienst
│       │       ├── settings/              # SharedPreferences und Einstellungen, App-Sprache
│       │       └── ui/                    # Compose-Bildschirme, Karte, Diagramme, Theme
│       └── test/java/com/example/pulse/   # JVM-Tests inkl. Robolectric-Glue-Tests
├── gradle/wrapper/                       # Gradle 8.9
├── build.gradle.kts                     # Plugin-Versionen
├── settings.gradle.kts                  # rootProject.name = "Pulse"
└── gradlew, gradlew.bat
```

---

## Architektur

- **Ein Modul** `:app`, keine Bibliotheksmodule, keine DI-Frameworks, keine Navigationslib.
- **App-Level-Engines** (`PulseEngine`, `WorkoutEngine`) entstehen lazy in `PulseApplication`
  und halten Zustand in `StateFlow`. Bildschirme erhalten sie über ViewModels, sodass die
  Aufzeichnung UI-Neuerstellung überlebt.
- **ViewModels** sind dünne Adapter: Sie sammeln Flows, verarbeiten Aktionen, koordinieren Export/Sicherungen.
- **Compose-UI** ohne XML-Layouts: Navigation per `when` über den gewählten Tab, Zustand per
  `rememberSaveable` / `SaveableStateHolder`.
- **Speicherung** ohne Room/Datenbank: `SharedPreferences` für Einstellungen, JSON-Dateien im
  internen Verzeichnis für Pläne und Aufzeichnungen.
- **Reine Logik ist in Android-freie Klassen ausgelagert** (`SpeedSmoother`, `CadenceSmoother`,
  `StepDetector`, `WorkoutStats`, `HrZones`, `GpxExport`, `FitExport`, `AutoPauseLogic`,
  `IntervalCountdownLogic`, `VoiceCoachLogic`, `InZonePraiseLogic`, `GoalRecoveryLogic`,
  `CadenceMetronomeLogic`, `KilometerAnnouncement`) und per JVM-Tests abgedeckt.
  Lokalisierte Satzvorlagen werden als Data-Class-Parameter mit russischen Standardwerten übergeben.

---

## Gespeicherte Daten und Formate

Alle Daten liegen im internen App-Verzeichnis (`filesDir`) und werden nirgendshin gesendet.

### Trainingsaufzeichnungen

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

- `t` — Millisekunden seit Trainingsstart;
- `hr` — bpm; `cadence` — Schritte/min; `speedKmh` — km/h; `ts` — absolute Sample-Zeit;
- `tempC` — Lufttemperatur in °C: Telefon-Sensor oder Open-Meteo per GPS (einmal beim ersten
  genauen Fix, danach alle 15 Minuten);
- `altM` — Höhe in m: Barometer oder GPS-Höhe;
- `lat`/`lon` — Koordinaten (mit GPS);
- fehlende Felder werden weggelassen statt als `null` geschrieben; alte Aufzeichnungen ohne
  `cadence`/`tempC` werden weiterhin gelesen.

Neben jeder Aufzeichnung liegt `<Name>.accel.csv` — Rohdaten des Beschleunigungssensors (~50 Hz)
zur Schrittfrequenz-Diagnose. Sie ist nicht Teil von Sicherungen; eine Aufzeichnung ohne sie
bleibt voll funktionsfähig.

### Journal eines unfertigen Trainings

`filesDir/recordings/pending/<startedAtMillis>/`: `meta.json`, `samples.jsonl` (zeilenweise angehängt,
mit periodischem `fsync`), `accel.csv`. Beim App-Start werden sie zu normalen Aufzeichnungen;
leere werden gelöscht, beschädigte zu `*.json.corrupted` umbenannt.

### Trainingspläne

`filesDir/workouts.json` — ein JSON-Array von Trainings mit Blöcken und Intervallen.
Zieltypen: `hr` (bpm Min/Max), `pace` (s/km Min/Max), `speed` (km/h Min/Max).
Ein Intervall ohne `durationSeconds` läuft bis zum Tastendruck. Importierte Pläne werden semantisch
validiert (nicht-leere Blöcke/Intervalle, Wiederholungen 1–99, endliche geordnete Zielbereiche).
Beim ersten Start wird ein Demo-Plan erstellt.

### Sicherung

Erstellung per System-Speicherdialog; drei Arten: vollständig, nur Einstellungen, nur Trainings.
Das ZIP enthält `manifest.json`, `settings.json`, `workouts.json` und `recordings/*.json`.
Die Zusammensetzung wird aus den vorhandenen Dateien bestimmt, nicht nur aus `scope`.
Die Wiederherstellung validiert zuerst alles, ersetzt Pläne/Einstellungen falls vorhanden, fügt
Verlaufsaufzeichnungen hinzu (gleiche Namen überspringend) und macht bei Fehler rückgängig.
Sicherheitslimits: höchstens 5000 Einträge und 128 MB entpackt, Einzelobergrenzen
(Manifest 64 KB, Einstellungen 1 MB, Pläne 16 MB, Aufzeichnung 32 MB), keine absoluten Pfade,
`..` oder Backslashes. Wiederherstellung ist während eines laufenden Trainings blockiert.

### Export

- **GPX 1.1** — nur mit Koordinaten. Koordinaten und Zeit immer; Puls (`gpxtpx:hr`),
  Schrittfrequenz (`gpxtpx:cad`, in Umdrehungen), Temperatur (`gpxtpx:atemp`), Höhe (`ele`)
  und Tempo (`gpxtpx:spd`, m/s) werden in Einstellungen → Info → Sicherung → GPX-Export gewählt.
- **FIT** — Binärdatei mit gültigem Header (`.FIT`-Signatur, CRC) und Basis-Nachrichtensatz:
  `file_id`, Start-/Stopp-Ereignisse, `record` pro Sample (strikt steigende Zeitstempel), `lap` und `session`.
- **CSV** — Rohdaten des Beschleunigungssensors, wenn gespeichert (~5–6 MB pro Stunde).
- **Trainingsplan (JSON)** — Teilen-Button in der Trainingsliste; Import per Einstellungen → Info → Sicherung.
- **PNG** — Zusammenfassungs-Snapshot in die Galerie per `MediaStore` (ab Android 10: Bilder/Rhythmus).

Exportdateien landen in `cacheDir/exports/` mit bereinigten Namen und werden per `FileProvider` geteilt.

### Update-Prüfung

Beim Kaltstart (nur Release-Builds) fragt die App `api.github.com/repos/Gavabkv/rythm/releases/latest` ab,
vergleicht das Tag mit der installierten Version und bietet — wenn neuer und nicht zuvor verworfen —
den Release-APK-Download in der App plus System-Installer an.

---

## Technologien

- **Kotlin 2.0.20**, JDK 17, Gradle 8.9, AGP 8.5.2.
- **Jetpack Compose** + Material 3 (`compose-bom 2024.09.02`), `material-icons-extended`.
- **AndroidX**: `core-ktx`, `activity-compose`, `lifecycle-viewmodel-compose`,
  `lifecycle-runtime-compose`.
- **Coroutines / Flow**: `StateFlow` für Zustand, `SupervisorJob` für Engines.
- **osmdroid 6.1.20** — OpenStreetMap-Karte; Kacheln im Cache `cacheDir`.
- **Bluetooth LE / GATT** — Pulsgurt.
- **SensorManager** — Beschleunigungssensor (Schrittfrequenz), Barometer (Höhe), Lufttemperatur.
- **HttpURLConnection + org.json** — Open-Meteo-Temperatur und GitHub-Release-Prüfung.
- **LocationManager (GPS)** — Tempo, Pace, Strecke.
- **TextToSpeech** in der gewählten App-Sprache — Sprachcoach.
- **SoundPool** — Schrittfrequenz-Metronom.
- **SharedPreferences + org.json** — Einstellungen und Daten; kein Room, Retrofit oder Firebase.

---

## Datenschutz

- Keine Registrierung, Konten, Analysen, Werbung oder Tracker.
- Trainingsdaten, Einstellungen und Aufzeichnungen verlassen das Gerät nie; das Netz wird nur für
  OpenStreetMap-Kacheln, Open-Meteo-Temperatur (Koordinaten auf ~11 m gerundet, ohne IDs)
  und GitHub-Release-Updates genutzt.
- Sicherungen und Exporte entstehen nur auf ausdrückliche Nutzeraktion und werden gespeichert,
  wohin der Nutzer wählt.
- Die Installation von Sprachdaten der gewählten Sprache erfolgt durch die System-TTS-Engine auf Wunsch.

---

## Einschränkungen

- Nur der **BLE-Heart-Rate-Service** wird unterstützt; kein ANT+ und keine Herstellerprotokolle.
- **Ein** Pulsgurt zur Zeit.
- Die Schrittfrequenz kommt vom **Beschleunigungssensor des Telefons**: Genauigkeit hängt vom Tragen ab.
- Die Karte braucht Kachel-Downloads; Offline-Nutzung ist auf den Kachel-Cache begrenzt.
- Keine geräteübergreifende Synchronisierung und keine Cloud-Konten.
- **Lufttemperatur**: Der Hardware-Sensor ist selten (Emulatoren liefern Müll, der verworfen wird),
  daher wird meist Open-Meteo genutzt; angefragt nur bei genauem GPS-Fix (bis 50 m),
  höchstens alle 15 Minuten; ohne Netz/GPS steht dort „—".
- **Höhenmeter**: Ohne Barometer ist die GPS-Höhe rauschiger; Schritte unter 3 m werden ignoriert
  und Sprünge über 30 m verworfen, sodass flache Läufe nahe null zeigen statt exakter Werte.
- Die Release-Signatur kommt aus `KEYSTORE_*`-Umgebungsvariablen; ohne sie ist die Release-APK unsigniert.
  R8-Minifizierung läuft im Modus „App-Klassen behalten" (Enum-Namen stecken in gespeicherten Einstellungen).
- Der FIT-Export ist handgeschrieben mit dem Basis-Nachrichtensatz; optionale Erweiterungsfelder fehlen.
- Dezimaltrenner in Zahlen bleiben in allen Sprachen Kommas (von TTS lesbar; bewusst).
- Sprachwechsel wirken auf die Oberfläche bei der nächsten Activity-Neuerstellung (sofort bei Wahl
  in den Einstellungen) und auf die Sprachausgabe sofort.

---

## TODO

Geplante Verbesserungen. Umgesetzte Punkte brauchen Geräteprüfung und Tests.

---

## Entwicklung

### Code-Stil

- Kotlin, offizieller Stil, 4 Leerzeichen Einrückung.
- Nutzer-Texte liegen in `res/values*/strings.xml` (8 Locales); Sprachvorlagen sind Data Classes
  mit russischen Standardwerten, lokalisierte Werte baut `AppSettings` aus Ressourcen.
- Schwere Logik und Mathematik in separate Klassen ohne `Context` — leicht testbar.
- Nie den Hauptthread blockieren: Dateioperationen auf `Dispatchers.IO` oder dediziertem Executor.
- JSON-Dateien nur per `atomicWrite` schreiben (Temp-Datei + fsync + Umbenennen).
- Kommentare erklären das „Warum", nicht das „Was".

### Kleine Funktion hinzufügen

1. Logik — in eine separate Klasse ihres Pakets (`workout`, `location`, `voice`, ...) mit reinen Eingaben.
2. Test — in `app/src/test/java/com/example/pulse`, JUnit 4 + `org.json`.
3. Zustand — in `PulseEngine` / `WorkoutEngine` als `StateFlow` (wenn er einen Bildschirm überlebt).
4. UI — in `com.example.pulse.ui`, gesammelt mit `collectAsStateWithLifecycle`.
5. Neue Texte — Schlüssel in allen `values*/strings.xml` ergänzen (identische Schlüsselmengen behalten).

### Nützliche Befehle

```bash
gradlew.bat testDebugUnitTest      # Tests
gradlew.bat lintDebug              # Android Lint
gradlew.bat assembleDebug          # Debug-APK
gradlew.bat installDebug           # bauen und auf Gerät installieren
```

### Debuggen ohne Hardware

Aktiviere den Demo-Modus (Einstellungen → Info → Version 10-mal tippen) und dann „Demo-Modus ohne Sensor":
Der echte Gurt wird getrennt und Puls (und Schrittfrequenz ohne Beschleunigungssensor) werden generiert.
Beim Verlassen des Demo-Modus werden Daten zurückgesetzt und der gespeicherte Sensor erneut verbunden.

---

## Lizenz

Veröffentlicht unter der [MIT-Lizenz](LICENSE).
