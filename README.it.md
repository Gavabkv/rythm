# Ritmo

[Русский](README.md) · [English](README.en.md) · [Español](README.es.md) · [Deutsch](README.de.md) · [日本語](README.ja.md) · [Français](README.fr.md) · [Português](README.pt.md) · [Italiano](README.it.md)

App Android per corsa e camminata: frequenza cardiaca da sensore Bluetooth, cadenza dall'accelerometro del telefono,
velocità e passo GPS, allenamenti a intervalli con allenatore vocale e metronomo, cronologia con mappa e grafici,
esportazione in GPX e FIT.

L'app è completamente locale: nessun account, server, analisi o sincronizzazione cloud.
Tutti gli allenamenti, le impostazioni e le registrazioni restano sul dispositivo.

- **Nome:** Ritmo
- **Pacchetto:** `com.example.pulse`
- **Versione:** 1.2.2 (versionCode 5)
- **Android minimo:** 8.0 (API 26)
- **Android di destinazione:** 16 (API 36)
- **Lingue dell'interfaccia:** russo, inglese, spagnolo, tedesco, giapponese, francese, portoghese, italiano (Impostazioni → Lingua; lingua di sistema per impostazione predefinita)

## Screenshot

| Monitor | Allenamenti |
|---|---|
| <img src="docs/screenshots/monitor.png" width="300" alt="Monitor"> | <img src="docs/screenshots/workouts.png" width="300" alt="Allenamenti"> |

| Cronologia | Impostazioni |
|---|---|
| <img src="docs/screenshots/history.png" width="300" alt="Cronologia"> | <img src="docs/screenshots/settings.png" width="300" alt="Impostazioni"> |

---

## Contenuti

- [Funzionalità](#funzionalità)
- [Schermate](#schermate)
- [Requisiti del dispositivo](#requisiti-del-dispositivo)
- [Installazione](#installazione)
- [Compilazione dai sorgenti](#compilazione-dai-sorgenti)
- [Test](#test)
- [Avvio rapido](#avvio-rapido)
- [Autorizzazioni](#autorizzazioni)
- [Struttura del progetto](#struttura-del-progetto)
- [Architettura](#architettura)
- [Dati salvati e formati](#dati-salvati-e-formati)
- [Tecnologie](#tecnologie)
- [Privacy](#privacy)
- [Limitazioni](#limitazioni)
- [TODO](#todo)
- [Sviluppo](#sviluppo)
- [Licenza](#licenza)

---

## Funzionalità

### Sensori e misurazione

- **Fascia cardiaca Bluetooth LE** — profilo standard Heart Rate Service (`0x180D`),
  misurazione (`0x2A37`). Funziona con qualsiasi fascia toracica, orologio o sensore ottico compatibile.
- **Ricerca e connessione del sensore** dalle impostazioni, con visualizzazione RSSI, timeout di scansione e connessione.
- **Riconnessione automatica** all'ultimo sensore all'avvio dell'app, all'attivazione del Bluetooth e durante l'allenamento,
  con ritardo crescente da 5 a 60 secondi.
- **Freschezza dei dati** contro letture congelate: frequenza cardiaca e velocità si nascondono se non aggiornate
  da 10 secondi; un fix GPS è obsoleto dopo 5 secondi.
- **Cadenza senza footpod** — dall'accelerometro del telefono: rilevatore di passi, cadenza come mediana
  delle durate della falcata (due passi) — robusta a intervalli alternati corti/lunghi, passi mancati e raddoppiati;
  azzeramento dopo 3 secondi senza passi, smoothing configurabile e un valore smussato separato di 10 secondi per il metronomo.
- **Velocità e passo GPS** — stima dallo spostamento tra i fix con precisione e velocità Doppler,
  smoothing e taglio allo stop (sotto 1,8 km/h la velocità è mostrata a 0).
- **Distanza dal percorso, non dall'integrale di velocità** — il percorso è sommato dagli spostamenti tra
  punti GPS accettati, con soglia di rumore (~3 m, crescente con precisione peggiore) e rifiuto degli outlier.
  Pause, inversioni e perdite di segnale non aggiungono più metri fantasma, e il totale corrisponde alla lunghezza dello stesso percorso in GPX.
  Senza GPS (tapis roulant) la distanza usa ancora la velocità salvata.
- **Controllo qualità GPS** — registrazione di percorso e velocità inizia solo dopo due fix precisi consecutivi,
  così un avvio impreciso non crea picchi di velocità né metri extra. Dopo una perdita di segnale più lunga del tempo configurato,
  percorso e velocità non vengono scritti e si apre un nuovo segmento al ritorno del segnale: la distanza sconosciuta non entra mai nel totale,
  mentre frequenza cardiaca, cadenza e tempo continuano. I salti di coordinate irraggiungibili alla velocità attuale
  sono trattati come spoofing e rifiutati finché il GPS non torna in un luogo plausibile. Un ricevitore congelato dopo una lunga sosta
  è riconosciuto come recupero del segnale, non teletrasporto.
- **Interruzioni oneste del percorso** — in caso di perdita GPS, linea della mappa, colorazione della cronologia e GPX/FIT si spezzano in segmenti separati
  invece di collegare punti attraverso distanza sconosciuta.
- **Lunghezza media della falcata** — distanza percorsa mentre la cadenza era nota divisa per il numero stimato di passi
  (cadenza × tempo). Nascosta sotto 20 m o 20 passi affinché il rumore non produca un «passo» di un chilometro.
- **Velocità massima e velocità media in movimento** — il riepilogo mostra la velocità massima della registrazione e la velocità media in movimento
  (le soste non la trascinano verso il basso).
- **Temperatura dell'aria** — sensore hardware `TYPE_AMBIENT_TEMPERATURE` per primo se presente e plausibile;
  altrimenti meteo corrente da Open-Meteo tramite un fix GPS preciso (entro 50 m). Mostrata nell'intestazione del monitor,
  scritta in ogni campione; la cronologia mostra la media.
- **Dislivello** — dal barometro (`TYPE_PRESSURE`) o altitudine GPS. Passi sotto 3 m sono ignorati
  e salti sopra 30 m sono trattati come errori del sensore.

### Schermata monitor

- Mappa OpenStreetMap (osmdroid) con posizione attuale e percorso. La mappa si sposta e zooma liberamente;
  dopo uno spostamento, la centratura automatica si ferma e il pulsante in basso a destra riporta alla posizione.
- Frequenza cardiaca, cadenza, velocità e passo in grandi riquadri, ciascuno nascondibile.
- Intestazione: stato del sensore cardiaco a sinistra, temperatura dell'aria a destra.
- Grafico combinato delle metriche dell'ultimo minuto.
- Impostazioni di spessore, trasparenza e colore della linea del percorso.
- **Oscuramento della mappa** (0–90%, predefinito 35%): le tessere sono attenuate mentre percorso e marcatore restano luminosi.
- Modalità schermo sempre attivo (`FLAG_KEEP_SCREEN_ON`) per le uscite lunghe.
- Suggerimenti GPS sulla mappa: «In attesa del GPS…» oppure «GPS disattivato — attiva la posizione». Con precisione insufficiente o coordinate ritenute inaffidabili, marcatore di posizione e velocità sono nascosti.
- **Pulsante «Avvia registrazione»** in basso: avvia immediatamente una registrazione libera — un blocco, un intervallo
  senza limite di tempo o obiettivo. La registrazione si apre nella scheda Allenamenti; durante l'esecuzione il pulsante recita «Vai all'allenamento».

### Allenamenti

- Elenco dei piani; il pulsante **«Crea piano di allenamento»** è fissato in basso. Una registrazione libera senza piano parte dal monitor.
- Costruttore di piani: un allenamento consiste di **blocchi** con un numero di ripetizioni; un blocco consiste di **intervalli**.
  Una riga di blocco compatta; il numero cambia con −/+ o inserimento manuale (1–99).
- Un intervallo ha una durata in secondi oppure dura **fino alla pressione del pulsante**.
- Obiettivo dell'intervallo tramite chip sotto l'etichetta «Obiettivo»:
  - **zona di frequenza cardiaca** (min–max bpm);
  - **passo** (min–max per chilometro);
  - **velocità** (min–max km/h);
  - **«Nessun obiettivo»**.
- Durante un intervallo viene mostrato un suggerimento: «in zona», «accelera», «rallenta» oppure
  «nessun dato — collega il sensore» (separatamente per frequenza cardiaca, passo e velocità).
- Annuncio vocale dell'inizio di ogni intervallo e del suo obiettivo, incluso il valore attuale quando disponibile:
  «Riscaldamento. Frequenza cardiaca attuale 162, obiettivo 130–135».
- **Conto alla rovescia di fine intervallo** a 1 ora, 30, 10, 5 e 2 minuti, 1 minuto, 30, 15, 10, 5 secondi
  e gli ultimi 4–1 secondi; a 30 secondi viene annunciato anche l'intervallo successivo.
- Pulsanti manuali **Pausa / Riprendi**, **Termina intervallo** e **Termina allenamento**.
- **Pausa automatica**: stop dopo 5 secondi di immobilità (sotto 0,3 m/s), ripresa dopo 2 secondi di movimento
  (sopra 1,0 m/s). Senza velocità GPS si usa la cadenza, quindi la pausa automatica funziona anche senza ricevitore.
- **Metronomo di cadenza**: clic alla cadenza obiettivo dell'intervallo con variazione di tempo limitata.
  Modalità: «passo» (un clic per passo), «coppia di passi» (metà frequenza, stesso piede), «due toni»
  (ogni passo, piede sinistro e destro suonano diversamente); predefinito «passo».
- Protezione da avvio accidentale: se mancano le autorizzazioni sensore/posizione, l'app avverte che
  la registrazione sarà senza frequenza cardiaca, cadenza e percorso GPS.
- Conferma all'uscita: salva, esci senza salvare oppure annulla.
- Gli allenamenti brevi (<500 m) chiedono se salvarli dopo la fine; il rifiuto è confermato una volta in più.
- La registrazione sopravvive alla morte del processo: i campioni sono aggiunti a un diario su disco e ripristinati al successivo avvio.
  Il log grezzo dell'accelerometro è salvato con l'allenamento per la diagnostica della cadenza (esportazione CSV dalla cronologia).

### Allenatore vocale

- Sintesi vocale nella lingua selezionata dell'app (TTS Android) con categorie di volume separate:
  suggerimenti, chilometri, altri messaggi, metronomo.
- Frasi configurabili per accelerare, rallentare ed elogiare; più varianti separate da virgole sono scelte casualmente.
- Suggerimenti fuori obiettivo con impostazioni separate: quando parlare per primo, intervallo di ripetizione, quando aggiungere il valore attuale
  e il confine obiettivo. Vicino al confine i suggerimenti si ripetono più spesso: scarto <2% — il doppio della frequenza,
  2–3% — 1,5× (percentuale del confine più vicino).
- Elogio per restare in zona: ogni 2 minuti nella zona obiettivo l'allenatore elogia e annuncia la media.
- **Annuncio di recupero**: dopo essere stato fuori obiettivo più a lungo di una soglia (impostazione, predefinito 40 s)
  e tornato in zona per un tempo di conferma (impostazione, predefinito 10 s), l'allenatore annuncia il valore attuale.
- **Annunci a ogni chilometro**: distanza totale, passo medio, frequenza cardiaca media e marchi di record,
  ciascuno attivabile. I numeri sono pronunciati in lettere (in russo con i casi corretti), in cifre nelle altre lingue.
- Gestione dei dati vocali TTS mancanti per la lingua selezionata: spiegazione e pulsante di installazione.

### Cronologia

- Elenco degli allenamenti salvati con data, nome, tempo, distanza e medie.
- **Statistiche** — una scheda in alto apre un riepilogo su tutte le registrazioni: chilometri totali, tempo e allenamenti,
  passo, velocità, frequenza cardiaca e cadenza medi, distanza media per allenamento. Mese e anno correnti confrontati con il periodo precedente
  (variazione di distanza in percentuale, variazione di passo in s/km). Tabelle mensili e annuali; i mesi vuoti sono omessi.
- Riepilogo dettagliato: tempo, distanza, passo e velocità, frequenza cardiaca, cadenza, velocità massima, velocità media in movimento,
  falcata media, temperatura dell'aria, dislivello positivo e negativo, frazioni chilometriche. Mappa in alto, schede delle metriche sotto.
- **Elogio del record**: le metriche sono confrontate con allenamenti dello stesso tipo (anno, poi mese, poi settimana);
  la prima migliore metrica vince la scheda di elogio.
- Tempo nelle zone di frequenza cardiaca (per età o confini manuali).
- Grafici di frequenza cardiaca, cadenza e velocità con zoom per intervallo selezionato.
- **Percorso colorato per velocità**: parti lente in blu, veloci in rosso; legenda con intervallo percentilico 5–95.
- **Esportazione GPX** con parametri selezionabili (frequenza cardiaca, cadenza, temperatura, altitudine, velocità;
  coordinate e ora sempre scritti) ed **esportazione FIT** (compatibile Garmin).
- **Esportazione CSV dell'accelerometro** dei campioni grezzi, quando salvata.
- **Istantanea PNG del riepilogo** resa nella galleria (Android 10+: Immagini/Ritmo).
- Eliminazione delle registrazioni.

### Impostazioni

| Sezione | Cosa viene configurato |
| --- | --- |
| Sensori e GPS | Connessione del sensore cardiaco, frequenza di registrazione, smoothing di cadenza e velocità, qualità GPS |
| Allenatore vocale | Voce, annunci degli intervalli, frequenza e dettagli dei suggerimenti, frasi, annunci chilometrici; dentro — «Volume» |
| Lingua | Sistema (auto) o una delle 8 lingue di interfaccia/voce |
| Zone di frequenza cardiaca | Età, formula della FC massima, confini manuali delle cinque zone |
| Allenamento | Metronomo di cadenza in alto, pausa automatica sotto |
| Visualizzazione | Linea del percorso (spessore, trasparenza, colore) e Mappa (oscuramento con anteprima) in alto, grafici del monitor e schermo sempre attivo sotto |
| Informazioni | Backup (completo/solo impostazioni/solo allenamenti; impostazioni di esportazione GPX, importazione allenamento) in alto; versione, modalità demo nascosta, lavoro in background sotto |

- **Zone di frequenza cardiaca**: FC massima secondo `205.8 − 0.685 × età`, cinque zone dal 50–60% al 90–100%.
  I confini manuali sono validati (10 valori, 30–230 bpm, monotoni).
- **Qualità GPS**: interruttore generale; precisione massima per la registrazione (15/25/40 m), timeout di perdita del segnale
  (10/15/30 s), velocità minima plausibile di salto (30/50/80 km/h).
- **Modalità demo senza sensore**: tocca 10 volte la scheda versione in Informazioni per sbloccare un interruttore che
  genera frequenza cardiaca plausibile (e cadenza senza accelerometro) per test senza hardware.

### Affidabilità

- I motori vivono nello scope dell'applicazione, non di una schermata: allenamento e connessione al sensore sopravvivono
  alla ricreazione dell'activity (rotazione, scorrimento dai recenti).
- **Servizio in primo piano** con tipi `location` e `connectedDevice`, notifica e `WakeLock`
  durante l'allenamento. La notifica si aggiorna ogni secondo (nome dell'allenamento, tempo,
  distanza, numero dell'intervallo) e contiene i pulsanti Pausa/Riprendi e Termina.
- **Diario di registrazione su disco** (`meta.json` + `samples.jsonl`) scritto riga per riga durante l'allenamento.
  Se il processo viene terminato, al successivo avvio il diario diventa una normale registrazione salvata,
  e l'app mostra un dialogo «Allenamento ripristinato» con nome e ora di inizio.
- Scrittura atomica dei file (file temporaneo + `fsync` + rinomina), quindi un errore non lascia dati scritti a metà.
- Le registrazioni danneggiate sono rinominate in `*.json.corrupted` invece di sparire in silenzio.
- Il ripristino del backup valida prima tutti i dati e fa rollback in caso di errore.
- **Aggiornamento automatico**: all'avvio a freddo (build di release), l'app controlla GitHub Releases; una versione più recente
  apre un dialogo con le note di rilascio, download APK in-app con avanzamento, poi l'installer di sistema.
  Una versione rifiutata non viene più offerta. Le build debug saltano il controllo.

---

## Schermate

| Schermata | Scopo |
| --- | --- |
| **Monitor** | Mappa (scorrimento e centratura liberi), frequenza cardiaca, cadenza, velocità/passo attuali, grafici dell'ultimo minuto |
| **Allenamenti** | Elenco dei piani, crea/modifica, condividi un file di piano, avvia allenamento a intervalli, suggerimenti obiettivo, riepilogo finale |
| **Cronologia** | Statistiche globali, registrazioni: riepilogo, frazioni, zone, grafici, mappa, esportazione GPX/FIT, istantanea in galleria |
| **Impostazioni** | Sensori, voce con volume, lingua, zone, allenamento con metronomo, visualizzazione; backup in Informazioni |

La navigazione è una barra inferiore a quattro schede. Se all'avvio mancano le autorizzazioni Bluetooth/posizione,
viene mostrato un dialogo con pulsanti Consenti/Dopo.

---

## Requisiti del dispositivo

- Android 8.0 (API 26) o successivo.
- **Bluetooth LE** è richiesto per la fascia cardiaca (`required="true"` nel manifest):
  lo store non offrirà l'app su dispositivi senza BLE; il sideload funziona comunque, solo senza sensore.
- **GPS** è opzionale nel manifest: senza di esso funzionano frequenza cardiaca e cadenza, ma non passo, velocità,
  percorso né esportazione GPX/FIT.
- **Accelerometro** — per la cadenza; senza, la cadenza non viene calcolata.
- Una fascia cardiaca con profilo Heart Rate Service. ANT+ e protocolli proprietari non sono supportati.

---

## Installazione

### APK pronto

```bash
# Windows
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Linux / macOS
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Quindi avvia Ritmo, concedi le autorizzazioni e collega la fascia in **Impostazioni → Sensori e GPS → Sensore cardiaco**.

### Compilazione in Android Studio

1. Apri la directory del progetto in Android Studio (Koala Feature Drop 2024.1.2 o successivo).
2. Attendi la sincronizzazione di Gradle — SDK 36 verrà scaricato automaticamente.
3. Esegui la configurazione `app` su un dispositivo Android 8.0+.

---

## Compilazione dai sorgenti

### Requisiti

| Componente | Versione |
| --- | --- |
| JDK | 17 (richiesto — `sourceCompatibility`/`jvmTarget` 17) |
| Android SDK Platform | 36 |
| Android Gradle Plugin | 8.5.2 |
| Gradle | 8.9 (tramite wrapper) |
| Kotlin | 2.0.20 |
| Compose BOM | 2024.09.02 |

### Riga di comando

```bash
# Percorso dell'Android SDK: file local.properties o variabile ANDROID_HOME
# local.properties è creato automaticamente da Android Studio e non è in git

# Windows
gradlew.bat assembleDebug

# Linux / macOS
./gradlew assembleDebug
```

APK pronto: `app/build/outputs/apk/debug/app-debug.apk`.

Altri comandi utili:

```bash
gradlew.bat assembleRelease     # build di release (R8 + shrink; firma da env KEYSTORE_*)
gradlew.bat installDebug        # compila e installa su un dispositivo connesso
gradlew.bat clean               # pulisci gli artefatti
```

Build di release: minificazione R8 e shrink delle risorse abilitati (`app/proguard-rules.pro` non offusca
le classi dell'app — i nomi degli enum sono usati nelle impostazioni salvate). La firma viene dalle variabili d'ambiente
`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (segreti CI); senza di esse viene compilato un APK non firmato.
La CI firma automaticamente quando è impostato il segreto `KEYSTORE_BASE64`.

---

## Test

Il progetto ha 56 file di test e 521 test JVM (`app/src/test`, JUnit 4 + Robolectric) più 8 test strumentati
(`app/src/androidTest`). Coprono la logica verificabile senza dispositivo: distanza del percorso,
filtro qualità GPS e interruzioni dei segmenti, rilevatore di passi e smoothing, stima della velocità, parsing della frequenza cardiaca,
zone di frequenza cardiaca, statistiche e frazioni (inclusi falcata media e dislivello), colorazione del percorso per velocità,
formato meteo e regole di richiesta, formati GPX/FIT, diario di registrazione, backup, allenatore vocale, metronomo,
pausa automatica, suggerimenti, navigazione delle impostazioni e scelta del record per l'elogio. Il codice glue (motori, TTS, metronomo, servizio in primo piano,
client BLE, ViewModel) è inoltre coperto da test Robolectric nel pacchetto `glue`;
la copertura è riportata da Kover (`koverXmlReport`/`koverHtmlReport`): ~80% delle righe esclusa la UI
(~40% inclusa la UI).

```bash
# tutti i test
gradlew.bat testDebugUnitTest

# una classe
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest"

# un test
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest.kilometerSplitFreezesAndNewKmStarts"
```

Report HTML: `app/build/reports/tests/testDebugUnitTest/index.html`.

I test JVM usano la vera libreria `org.json`, quindi non è necessario alcun emulatore.

I test strumentati (`app/src/androidTest`, JUnit4 + `androidx.test` + test UI Compose) girano su
emulatore/dispositivo: `gradlew.bat connectedDebugAndroidTest`. Report:
`app/build/reports/androidTests/connected`.

---

## Avvio rapido

1. **Installa l'app** e avviala.
2. **Concedi le autorizzazioni** nel dialogo iniziale: Bluetooth e posizione. Le notifiche possono essere concesse dopo.
3. **Collega una fascia cardiaca**: Impostazioni → Sensore cardiaco → Cerca sensori. Assicurati che la fascia sia indossata e inumidita,
   Bluetooth attivo. Scegli il dispositivo dall'elenco.
4. **Controlla il monitor**: scheda Monitor. La riga di stato mostra lo stato del sensore, la mappa lo stato GPS;
   all'aperto attendi qualche secondo: la registrazione inizia dopo due fix GPS precisi consecutivi.
5. **Registrazione rapida**: il pulsante Avvia registrazione in basso nel monitor avvia una registrazione libera.
6. **Crea un allenamento**: scheda Allenamenti → Crea piano di allenamento in basso → aggiungi blocchi e intervalli.
7. **Avvialo** con Avvia: l'app conferma se alcuni sensori sono indisponibili. Segui i suggerimenti e la voce.
8. **Salva** la registrazione dopo la fine e aprila in Cronologia: mappa, grafici, zone, esportazione GPX/FIT, istantanea.
9. **Crea un backup**: Impostazioni → Informazioni → Backup → Crea backup.

Suggerimento: per una registrazione affidabile in background, esenta l'app dall'ottimizzazione della batteria
(Impostazioni → Informazioni → Aggiungi alle eccezioni batteria) e consenti le notifiche — senza di esse il
servizio in primo piano potrebbe essere fermato dal sistema.

---

## Autorizzazioni

| Autorizzazione | Perché |
| --- | --- |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) | Trovare e collegare la fascia |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (prima di Android 12, `maxSdkVersion=30`) | Stesso per le versioni precedenti |
| `ACCESS_FINE_LOCATION` | Percorso GPS, velocità e passo; necessario anche per la scansione BLE prima di Android 12 (`neverForLocation` per le scansioni) |
| `ACCESS_COARSE_LOCATION` | Posizione approssimativa come fallback |
| `POST_NOTIFICATIONS` | Notifica persistente dell'allenamento |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Funzionamento in background dell'allenamento |
| `REQUEST_INSTALL_PACKAGES` | Installare un aggiornamento scaricato (l'installer di sistema conferma) |
| `WAKE_LOCK` | Schermo e processo svegli durante la registrazione |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Suggerire di disattivare il risparmio batteria aggressivo |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Salvare l'istantanea PNG nella galleria su Android più vecchi |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Tessere OpenStreetMap, temperatura Open-Meteo, controlli/download aggiornamenti |

Le autorizzazioni sono richieste quando servono: Bluetooth alla ricerca di un sensore, posizione al primo
avvio di registrazione, notifiche all'avvio del servizio di allenamento.

---

## Struttura del progetto

```
rythm/
├── app/
│   ├── build.gradle.kts              # configurazione del modulo, dipendenze
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # autorizzazioni, activity, servizio, FileProvider
│       │   ├── res/values*/strings.xml  # stringhe UI in ru/en/es/de/ja/fr/pt/it
│       │   └── java/com/example/pulse/
│       │       ├── MainActivity.kt        # punto di ingresso, configurazione osmdroid, wrapping locale
│       │       ├── PulseApplication.kt    # singleton dei motori
│       │       ├── PulseEngine.kt         # frequenza cardiaca, cadenza, GPS, grafici, demo
│       │       ├── WorkoutEngine.kt       # macchina a stati dell'allenamento a intervalli, registrazione
│       │       ├── PulseViewModel.kt      # stato monitor/impostazioni
│       │       ├── WorkoutsViewModel.kt   # elenco piani, avvio, backup
│       │       ├── HistoryViewModel.kt    # cronologia, esportazione GPX/FIT
│       │       ├── ble/                   # client BLE, parser Heart Rate, modelli
│       │       ├── cadence/               # rilevatore di passi, tracker, smoothing
│       │       ├── location/              # velocità GPS, stimatore per spostamento, smoothing
│       │       ├── weather/               # temperatura corrente da Open-Meteo
│       │       ├── workout/               # piani, statistiche, registrazione, zone, esportazione
│       │       ├── voice/                 # TTS, logica dei suggerimenti, annunci chilometrici
│       │       ├── backup/                # formato backup ZIP e gestore
│       │       ├── update/                # controllo GitHub Releases e download APK
│       │       ├── service/               # servizio in primo piano dell'allenamento
│       │       ├── settings/              # SharedPreferences e impostazioni, lingua dell'app
│       │       └── ui/                    # schermate Compose, mappa, grafici, tema
│       └── test/java/com/example/pulse/   # test JVM incl. test Robolectric glue
├── gradle/wrapper/                       # Gradle 8.9
├── build.gradle.kts                     # versioni dei plugin
├── settings.gradle.kts                  # rootProject.name = "Pulse"
└── gradlew, gradlew.bat
```

---

## Architettura

- **Un modulo** `:app`, nessun modulo libreria, framework DI o libreria di navigazione.
- **Motori in scope applicazione** (`PulseEngine`, `WorkoutEngine`) creati pigriamente in
  `PulseApplication` e con stato in `StateFlow`. Le schermate vi accedono tramite ViewModel, quindi la registrazione
  non viene interrotta dalla ricreazione della UI.
- **ViewModel** sottili: raccolgono i Flow, gestiscono le azioni utente, coordinano esportazione/backup.
- **UI Compose** senza layout XML: la navigazione è un `when` sulla scheda selezionata, lo stato della schermata sopravvive
  tramite `rememberSaveable` / `SaveableStateHolder`.
- **Archiviazione** — niente Room o database: `SharedPreferences` per le impostazioni, file JSON nella directory interna
  per piani e registrazioni.
- **La logica pura è estratta in classi senza Android** (`SpeedSmoother`, `CadenceSmoother`, `StepDetector`,
  `WorkoutStats`, `HrZones`, `GpxExport`, `FitExport`, `AutoPauseLogic`, `IntervalCountdownLogic`,
  `VoiceCoachLogic`, `InZonePraiseLogic`, `GoalRecoveryLogic`, `CadenceMetronomeLogic`,
  `KilometerAnnouncement`), coperta da normali test JVM. I modelli di frasi localizzati sono passati come parametri data-class con valori russi
  predefiniti, così i valori predefiniti continuano a funzionare nei test.

---

## Dati salvati e formati

Tutti i dati vivono nella directory interna dell'app (`filesDir`) e non vengono mai inviati da nessuna parte.

### Registrazioni di allenamento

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

- `t` — millisecondi dall'inizio dell'allenamento;
- `hr` — bpm; `cadence` — passi/min; `speedKmh` — km/h; `ts` — tempo assoluto del campione;
- `tempC` — temperatura dell'aria, °C: sensore del telefono o Open-Meteo via GPS (una volta al primo fix preciso,
  poi ogni 15 minuti);
- `altM` — altitudine, m: barometro o altitudine GPS senza di esso;
- `lat`/`lon` — coordinate (con GPS);
- i campi mancanti sono omessi, non scritti come `null`; le registrazioni più vecchie senza `cadence`/`tempC` continuano a essere lette.

Accanto a una registrazione c'è `<nome>.accel.csv` — campioni grezzi dell'accelerometro (~50 Hz) per la diagnostica della cadenza.
Non fa parte dei backup; una registrazione senza di esso resta pienamente funzionale.

### Diario di un allenamento non completato

`filesDir/recordings/pending/<startedAtMillis>/`: `meta.json`, `samples.jsonl` (aggiunto per campione,
con `fsync` periodico), `accel.csv`. All'avvio diventano registrazioni normali; quelli vuoti sono eliminati,
quelli corrotti sono rinominati in `*.json.corrupted`.

### Piani di allenamento

`filesDir/workouts.json` — un array JSON di allenamenti con blocchi e intervalli.
Tipi di obiettivo: `hr` (bpm min/max), `pace` (s/km min/max), `speed` (km/h min/max).
Un intervallo senza `durationSeconds` dura fino alla pressione del pulsante. I piani importati sono validati
semanticamente (blocchi/intervalli non vuoti, ripetizioni 1..99, intervalli obiettivo finiti e ordinati) e rifiutati altrimenti.
Un piano dimostrativo è creato al primo avvio.

### Backup

Creato tramite il dialogo di salvataggio del sistema; tre tipi: completo, solo impostazioni, solo allenamenti.
Lo ZIP contiene `manifest.json`, `settings.json`, `workouts.json` e `recordings/*.json`.
La composizione è rilevata dai file presenti, non solo dal campo `scope`. Il ripristino valida prima tutto il JSON,
sostituisce piani/impostazioni se presenti, aggiunge le registrazioni della cronologia (saltando i file con lo stesso nome) e fa rollback in caso di errore.
Limiti di sicurezza: al massimo 5000 voci e 128 MB decompressi, tetti per voce
(manifest 64 KB, impostazioni 1 MB, piani 16 MB, registrazione 32 MB), nessun percorso assoluto, `..` o backslash.
Il ripristino è bloccato mentre un allenamento è in corso.

### Esportazione

- **GPX 1.1** — solo con coordinate. Coordinate e ora sempre scritti; frequenza cardiaca (`gpxtpx:hr`),
  cadenza (`gpxtpx:cad`, in rpm), temperatura (`gpxtpx:atemp`), altitudine (`ele`) e velocità
  (`gpxtpx:spd`, m/s) sono scelti in Impostazioni → Informazioni → Backup → Esportazione GPX.
- **FIT** — file binario con intestazione valida (firma `.FIT`, CRC) e il set di messaggi di base:
  `file_id`, eventi start/stop, `record` per campione (timestamp strettamente crescenti), `lap` e `session`.
- **CSV** — campioni grezzi dell'accelerometro, quando salvati (~5–6 MB all'ora).
- **Piano di allenamento (JSON)** — pulsante Condividi nell'elenco allenamenti; importato tramite Impostazioni → Informazioni → Backup.
- **PNG** — istantanea del riepilogo salvata nella galleria tramite `MediaStore` (Android 10+: Immagini/Ritmo).

I file di esportazione sono scritti in `cacheDir/exports/` con nomi sanitizzati e condivisi tramite `FileProvider`.

### Controllo aggiornamenti

All'avvio a freddo (solo build di release), l'app interroga `api.github.com/repos/Gavabkv/rythm/releases/latest`,
confronta il tag con la versione installata e, se più recente e non rifiutata prima, offre un download in-app
dell'APK di rilascio seguito dall'installer di sistema.

---

## Tecnologie

- **Kotlin 2.0.20**, JDK 17, Gradle 8.9, AGP 8.5.2.
- **Jetpack Compose** + Material 3 (`compose-bom 2024.09.02`), `material-icons-extended`.
- **AndroidX**: `core-ktx`, `activity-compose`, `lifecycle-viewmodel-compose`,
  `lifecycle-runtime-compose`.
- **Coroutines / Flow**: `StateFlow` per lo stato, `SupervisorJob` per i motori.
- **osmdroid 6.1.20** — mappa OpenStreetMap; tessere in cache in `cacheDir`.
- **Bluetooth LE / GATT** — fascia cardiaca.
- **SensorManager** — cadenza da accelerometro, dislivello da barometro, temperatura dell'aria.
- **HttpURLConnection + org.json** — temperatura Open-Meteo e controlli delle release GitHub.
- **LocationManager (GPS)** — velocità, passo, percorso.
- **TextToSpeech** nella lingua selezionata dell'app — allenatore vocale.
- **SoundPool** — metronomo di cadenza.
- **SharedPreferences + org.json** — impostazioni e dati; niente Room, Retrofit o Firebase.

---

## Privacy

- Nessuna registrazione, account, analisi, pubblicità o tracciamento.
- Dati di allenamento, impostazioni e registrazioni non lasciano mai il dispositivo; la rete è usata solo per
  tessere OpenStreetMap, temperatura Open-Meteo (coordinate arrotondate a ~11 m, nessun identificatore),
  e controlli/download degli aggiornamenti GitHub.
- Backup ed esportazioni sono creati solo su azione esplicita dell'utente, salvati dove l'utente sceglie.
- L'installazione dei dati vocali per la lingua selezionata avviene dal motore TTS di sistema su tua richiesta.

---

## Limitazioni

- È supportato solo il **BLE Heart Rate Service**; niente ANT+ o protocolli proprietari.
- **Una** fascia cardiaca alla volta.
- La cadenza è calcolata dall'**accelerometro del telefono**: la precisione dipende da come si porta il telefono.
- La mappa necessita del download delle tessere; l'uso offline è limitato alle tessere in cache.
- Nessuna sincronizzazione tra dispositivi né account cloud.
- **Temperatura dell'aria**: il sensore hardware è raro (gli emulatori restituiscono spazzatura che viene scartata),
  quindi di solito si usa Open-Meteo; è richiesto solo con un fix GPS preciso (entro 50 m),
  al massimo ogni 15 minuti; senza rete/GPS mostra «—».
- **Dislivello**: senza barometro, l'altitudine GPS è più rumorosa; passi sotto 3 m sono ignorati e
  salti sopra 30 m scartati, quindi le corse pianeggianti mostrano un dislivello vicino a zero invece di valori esatti.
- La firma di release viene dalle variabili d'ambiente `KEYSTORE_*`; senza di esse l'APK di release non è firmato.
  La minificazione R8 gira in modalità mantieni-le-classi-dell'app (nomi degli enum sono usati nelle impostazioni salvate).
- L'esportazione FIT è scritta a mano con il set di messaggi di base; i campi opzionali estesi non sono scritti.
- I separatori decimali nei numeri restano virgole in tutte le lingue (leggibili dal TTS; deliberato).
- I cambi di lingua si applicano alla UI alla successiva ricreazione dell'activity (immediatamente alla scelta nelle impostazioni)
  e alla sintesi vocale subito.

---

## TODO

Migliorie pianificate. Gli elementi segnati come implementati necessitano verifica su dispositivo e test.

---

## Sviluppo

### Stile di codice

- Kotlin, stile ufficiale, indentazione di 4 spazi.
- Le stringhe visibili all'utente vivono in `res/values*/strings.xml` (8 locale); i modelli vocali sono
  data class con valori russi predefiniti, valori localizzati costruiti in `AppSettings` dalle risorse.
- Logica pesante e matematica in classi separate senza `Context` — facili da testare.
- Non bloccare mai il thread principale: operazioni su file su `Dispatchers.IO` o un executor dedicato.
- I file JSON sono scritti solo tramite `atomicWrite` (temporaneo + fsync + rinomina).
- I commenti spiegano il «perché», non il «cosa».

### Aggiungere una piccola funzionalità

1. Logica — in una classe separata del suo pacchetto (`workout`, `location`, `voice`, ...) con input puri.
2. Test — in `app/src/test/java/com/example/pulse`, JUnit 4 + `org.json`.
3. Stato — in `PulseEngine` / `WorkoutEngine` come `StateFlow` (se sopravvive a una schermata).
4. UI — in `com.example.pulse.ui`, raccogliendo con `collectAsStateWithLifecycle`.
5. Nuove stringhe — aggiungi chiavi a tutti i file `values*/strings.xml` (mantieni insiemi di chiavi identici).

### Comandi utili

```bash
gradlew.bat testDebugUnitTest      # test
gradlew.bat lintDebug              # Android Lint
gradlew.bat assembleDebug          # APK debug
gradlew.bat installDebug           # compila e installa su un dispositivo
```

### Debug senza hardware

Abilita la modalità demo (Impostazioni → Informazioni → tocca la versione 10 volte), poi «Modalità demo senza sensore»:
la fascia reale è sconnessa e frequenza cardiaca (e cadenza senza accelerometro) sono generate.
Uscire dalla modalità demo azzera i dati e ritenta la connessione al sensore salvato.

---

## Licenza

Pubblicato sotto la [licenza MIT](LICENSE).
