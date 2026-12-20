# Rythme

[Русский](README.md) · [English](README.en.md) · [Español](README.es.md) · [Deutsch](README.de.md) · [日本語](README.ja.md) · [Français](README.fr.md) · [Português](README.pt.md) · [Italiano](README.it.md)

Application Android pour la course et la marche : fréquence cardiaque par capteur Bluetooth, cadence via l'accéléromètre du téléphone,
vitesse et allure GPS, entraînements par intervalles avec coach vocal et métronome, historique avec carte et graphiques,
exportation GPX et FIT.

L'application est entièrement locale : aucun compte, serveur, analyse ou synchronisation cloud.
Tous les entraînements, réglages et enregistrements restent sur l'appareil.

- **Nom :** Rythme
- **Paquet :** `com.example.pulse`
- **Version :** 1.2.2 (versionCode 5)
- **Android minimum :** 8.0 (API 26)
- **Android cible :** 16 (API 36)
- **Langues de l'interface :** russe, anglais, espagnol, allemand, japonais, français, portugais, italien (Réglages → Langue ; langue du système par défaut)

## Captures d'écran

| Moniteur | Entraînements |
|---|---|
| <img src="docs/screenshots/monitor.png" width="300" alt="Moniteur"> | <img src="docs/screenshots/workouts.png" width="300" alt="Entraînements"> |

| Historique | Réglages |
|---|---|
| <img src="docs/screenshots/history.png" width="300" alt="Historique"> | <img src="docs/screenshots/settings.png" width="300" alt="Réglages"> |

---

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Écrans](#écrans)
- [Configuration de l'appareil](#configuration-de-lappareil)
- [Installation](#installation)
- [Compilation depuis les sources](#compilation-depuis-les-sources)
- [Tests](#tests)
- [Démarrage rapide](#démarrage-rapide)
- [Autorisations](#autorisations)
- [Structure du projet](#structure-du-projet)
- [Architecture](#architecture)
- [Données enregistrées et formats](#données-enregistrées-et-formats)
- [Technologies](#technologies)
- [Confidentialité](#confidentialité)
- [Limites](#limites)
- [TODO](#todo)
- [Développement](#développement)
- [Licence](#licence)

---

## Fonctionnalités

### Capteurs et mesure

- **Ceinture cardiaque Bluetooth LE** — profil standard Heart Rate Service (`0x180D`),
  mesure (`0x2A37`). Toute ceinture pectorale, montre ou capteur optique compatible fonctionne.
- **Recherche et connexion du capteur** depuis les réglages, avec affichage RSSI, délais de scan et de connexion.
- **Reconnexion automatique** au dernier capteur au lancement de l'app, à l'activation du Bluetooth et pendant un entraînement,
  avec un délai croissant de 5 à 60 secondes.
- **Fraîcheur des données** contre les valeurs figées : fréquence cardiaque et vitesse se masquent si elles ne sont pas mises à jour
  depuis 10 secondes ; un fix GPS est périmé après 5 secondes.
- **Cadence sans footpod** — via l'accéléromètre du téléphone : détecteur de pas, cadence comme médiane
  des durées de foulée (deux pas) — robuste aux intervalles courts/longs alternés, pas manqués et doublés ;
  remise à zéro après 3 secondes sans pas, lissage configurable et une valeur lissée séparée de 10 secondes pour le métronome.
- **Vitesse et allure GPS** — estimées à partir du déplacement entre fixes avec précision et vitesse Doppler,
  lissage, et coupure à l'arrêt (sous 1,8 km/h la vitesse s'affiche à 0).
- **Distance issue du trajet, non de l'intégration de vitesse** — le parcours est sommé sur les déplacements entre
  points GPS acceptés, avec un seuil de bruit (~3 m, croissant avec une précision moindre) et le rejet des valeurs aberrantes.
  Les pauses, demi-tours et pertes de signal n'ajoutent plus de mètres fantômes, et le total correspond à la longueur du même trajet en GPX.
  Sans GPS (tapis), la distance utilise la vitesse enregistrée.
- **Contrôle qualité GPS** — l'enregistrement du parcours et de la vitesse ne démarre qu'après deux fixes précis consécutifs,
  pour qu'un départ imprécis ne crée ni pic de vitesse ni mètres supplémentaires. Après une perte de signal plus longue que le délai configuré,
  parcours et vitesse ne sont pas écrits et un nouveau segment s'ouvre au retour du signal : la distance inconnue n'entre jamais dans le total,
  tandis que fréquence cardiaque, cadence et temps continuent. Les sauts de coordonnées impossibles à atteindre à la vitesse actuelle
  sont traités comme une usurpation et rejetés jusqu'au retour du GPS à un endroit plausible. Un récepteur figé après un long arrêt
  est reconnu comme un retour de signal, non une téléportation.
- **Ruptures de trajet honnêtes** — en cas de perte GPS, la ligne de la carte, la coloration de l'historique et GPX/FIT se séparent en segments distincts
  au lieu de relier des points sur une distance inconnue.
- **Longueur moyenne de foulée** — distance parcourue quand la cadence était connue divisée par le nombre estimé de pas
  (cadence × temps). Masquée sous 20 m ou 20 pas pour que le bruit ne crée pas un « pas » d'un kilomètre.
- **Vitesse maximale et vitesse moyenne en mouvement** — le résumé affiche la vitesse maximale de l'enregistrement et la vitesse moyenne en mouvement
  (les arrêts ne la tirent pas vers le bas).
- **Température de l'air** — capteur matériel `TYPE_AMBIENT_TEMPERATURE` d'abord s'il est présent et plausible ;
  sinon météo actuelle d'Open-Meteo via un fix GPS précis (à 50 m près). Affichée dans l'en-tête du moniteur
  et écrite dans chaque échantillon ; l'historique affiche la moyenne.
- **Dénivelé** — via le baromètre (`TYPE_PRESSURE`) ou l'altitude GPS. Les pas de moins de 3 m sont ignorés
  et les sauts de plus de 30 m sont traités comme des erreurs de capteur.

### Écran du moniteur

- Carte OpenStreetMap (osmdroid) avec position actuelle et trajet. La carte se déplace et zoome librement ;
  après un déplacement, le centrage automatique s'arrête et le bouton en bas à droite ramène à la position.
- Fréquence cardiaque, cadence, vitesse et allure en grandes tuiles, chacune masquable.
- En-tête : état du capteur cardiaque à gauche, température de l'air à droite.
- Graphique combiné des mesures de la dernière minute.
- Réglages d'épaisseur, de transparence et de couleur de la ligne de trajet.
- **Assombrissement de la carte** (0–90 %, 35 % par défaut) : les tuiles sont atténuées, le trajet et le marqueur restent lumineux.
- Mode écran toujours allumé (`FLAG_KEEP_SCREEN_ON`) pour les longues sorties.
- Indications GPS sur la carte : « En attente du GPS… » ou « GPS désactivé — activez la localisation ».
  Quand la précision est insuffisante ou les coordonnées jugées peu fiables, le marqueur de position et la vitesse sont masqués.
- **Bouton « Démarrer l'enregistrement »** en bas : démarre immédiatement un enregistrement libre — un bloc, un intervalle
  sans limite de temps ni d'objectif. L'enregistrement s'ouvre sur l'onglet Entraînements ; pendant l'effort, le bouton indique « Aller à l'entraînement ».

### Entraînements

- Liste de plans ; le bouton **« Créer un plan d'entraînement »** est épinglé en bas. Un enregistrement libre sans plan démarre depuis le moniteur.
- Générateur de plans : un entraînement se compose de **blocs** avec un nombre de répétitions ; un bloc se compose d'**intervalles**.
  Une ligne de bloc compacte ; le nombre change avec −/+ ou par saisie manuelle (1–99).
- Un intervalle dure un nombre de secondes ou **jusqu'à l'appui sur le bouton**.
- Objectif d'intervalle via des puces sous le libellé « Objectif » :
  - **zone de fréquence cardiaque** (min–max bpm) ;
  - **allure** (min–max par kilomètre) ;
  - **vitesse** (min–max km/h) ;
  - **« Aucun objectif »**.
- Pendant un intervalle, une indication s'affiche : « dans la zone », « accélère », « ralentis » ou
  « aucune donnée — connecte le capteur » (séparément pour fréquence cardiaque, allure et vitesse).
- Annonce vocale du début de chaque intervalle et de son objectif, avec la valeur actuelle quand elle est disponible :
  « Échauffement. Fréquence cardiaque actuelle 162, objectif 130–135 ».
- **Compte à rebours de fin d'intervalle** à 1 heure, 30, 10, 5 et 2 minutes, 1 minute, 30, 15, 10, 5 secondes
  et les 4–1 dernières secondes ; à 30 secondes, le prochain intervalle est aussi nommé.
- Boutons manuels **Pause / Reprendre**, **Terminer l'intervalle** et **Terminer l'entraînement**.
- **Pause automatique** : arrêt après 5 secondes d'immobilité (sous 0,3 m/s), reprise après 2 secondes de mouvement
  (au-dessus de 1,0 m/s). Sans vitesse GPS, la cadence est utilisée à la place, donc la pause automatique fonctionne aussi sans récepteur.
- **Métronome de cadence** : clics à la cadence cible de l'intervalle avec une variation de tempo limitée.
  Modes : « pas » (un clic par pas), « paire de pas » (deux fois moins souvent, même pied), « deux tons »
  (chaque pas, les pieds gauche et droit sonnent différemment) ; « pas » par défaut.
- Protection contre un démarrage accidentel : si les autorisations capteur/localisation manquent, l'app avertit que
  l'enregistrement se fera sans fréquence cardiaque, cadence ni trajet GPS.
- Confirmation de sortie : enregistrer, quitter sans enregistrer, ou annuler.
- Les entraînements courts (<500 m) demandent s'ils doivent être enregistrés après la fin ; le refus est confirmé une fois de plus.
- L'enregistrement survit à la mort du processus : les échantillons sont ajoutés à un journal sur disque et restaurés au prochain lancement.
  Le journal brut de l'accéléromètre est enregistré avec l'entraînement pour le diagnostic de cadence (exportation CSV depuis l'historique).

### Coach vocal

- Synthèse vocale dans la langue choisie de l'app (TTS Android) avec des catégories de volume séparées :
  indications, kilomètres, autres messages, métronome.
- Formulations configurables pour aller plus vite, ralentir et féliciter ; plusieurs variantes séparées par des virgules sont choisies au hasard.
- Indications hors cible avec des réglages séparés : quand parler d'abord, intervalle de répétition, quand ajouter la valeur actuelle
  et la borne cible. Près de la borne, les indications se répètent plus vite : écart <2 % — deux fois plus souvent,
  2–3 % — 1,5× (pourcentage de la borne la plus proche).
- Félicitations pour rester dans la zone : toutes les 2 minutes dans la zone cible, le coach félicite et nomme la moyenne.
- **Annonce de retour dans la zone** : après être resté hors cible plus longtemps qu'un seuil (réglage, 40 s par défaut),
  en restant revenu dans la zone pendant un temps de confirmation (réglage, 10 s par défaut), le coach annonce la valeur actuelle.
- **Annonces kilométriques** : distance totale, allure moyenne, fréquence cardiaque moyenne et marques de record,
  chacune activable. Les nombres sont prononcés en toutes lettres (en russe avec les cas corrects), en chiffres dans les autres langues.
- Gestion des données vocales TTS manquantes pour la langue choisie : explication et bouton d'installation.

### Historique

- Liste des entraînements enregistrés avec date, nom, temps, distance et moyennes.
- **Statistiques** — une carte en haut ouvre un résumé sur tous les enregistrements : kilomètres totaux, temps et entraînements,
  allure, vitesse, fréquence cardiaque et cadence moyennes, distance moyenne par entraînement. Mois et année en cours comparés à la période précédente
  (variation de distance en pourcent, variation d'allure en s/km). Tableaux mensuels et annuels ; les mois vides sont omis.
- Résumé détaillé : temps, distance, allure et vitesse, fréquence cardiaque, cadence, vitesse maximale, vitesse moyenne en mouvement,
  foulée moyenne, température de l'air, dénivelé positif et négatif, fractions kilométriques. Carte en haut, cartes de mesures en dessous.
- **Félicitations de record** : les mesures sont comparées aux entraînements du même type (année, puis mois, puis semaine) ;
  la première meilleure mesure remporte la carte de félicitations.
- Temps passé dans les zones de fréquence cardiaque (par âge ou bornes manuelles).
- Graphiques de fréquence cardiaque, cadence et vitesse avec zoom par plage sélectionnée.
- **Trajet coloré par vitesse** : les parties lentes en bleu, rapides en rouge ; légende avec la plage du 5e–95e percentile.
- **Exportation GPX** avec paramètres sélectionnables (fréquence cardiaque, cadence, température, altitude, vitesse ;
  coordonnées et heure toujours écrites) et **exportation FIT** (compatible Garmin).
- **Exportation CSV de l'accéléromètre** des échantillons bruts, quand elle est enregistrée.
- **Capture PNG du résumé** rendue dans la galerie (Android 10+ : Images/Rythme).
- Suppression d'enregistrements.

### Réglages

| Section | Ce qui est configuré |
| --- | --- |
| Capteurs et GPS | Connexion du capteur cardiaque, taux d'enregistrement, lissage de la cadence et de la vitesse, qualité GPS |
| Coach vocal | Voix, annonces d'intervalles, fréquence et détails des indications, formulations, annonces kilométriques ; dedans — Volume |
| Langue | Système (auto) ou l'une des 8 langues d'interface/voix |
| Zones de fréquence cardiaque | Âge, formule de FC max, bornes manuelles des cinq zones |
| Entraînement | Métronome de cadence en haut, pause automatique en dessous |
| Affichage | Ligne de trajet (épaisseur, transparence, couleur) et Carte (assombrissement avec aperçu) en haut, graphiques du moniteur et écran toujours allumé en dessous |
| À propos | Sauvegarde (complète/réglages uniquement/entraînements uniquement ; réglages d'exportation GPX, importation d'entraînement) en haut ; version, mode démo caché, travail en arrière-plan en dessous |

- **Zones de fréquence cardiaque** : FC max selon `205.8 − 0.685 × âge`, cinq zones de 50–60 % à 90–100 %.
  Les bornes manuelles sont validées (10 valeurs, 30–230 bpm, monotones).
- **Qualité GPS** : interrupteur général ; précision maximale pour l'enregistrement (15/25/40 m), délai de perte de signal
  (10/15/30 s), vitesse minimale de saut plausible (30/50/80 km/h).
- **Mode démo sans capteur** : toucher 10 fois la carte de version dans À propos pour débloquer un interrupteur qui
  génère une fréquence cardiaque plausible (et une cadence sans accéléromètre) pour tester sans matériel.

### Fiabilité

- Les moteurs vivent dans le scope de l'application, pas d'un écran : l'entraînement et la connexion au capteur survivent
  à la recréation de l'activité (rotation, balayage depuis les récents).
- **Service au premier plan** avec les types `location` et `connectedDevice`, notification et `WakeLock`
  pendant l'entraînement. La notification se met à jour chaque seconde (nom de l'entraînement, temps,
  distance, numéro d'intervalle) et contient les boutons « Pause / Reprendre » et « Terminer ».
- **Journal d'enregistrement sur disque** (`meta.json` + `samples.jsonl`) écrit ligne par ligne pendant l'entraînement.
  Si le processus est tué, au prochain lancement le journal devient un enregistrement normal sauvegardé,
  et l'app affiche une boîte « Entraînement restauré » avec le nom et l'heure de début.
- Écriture atomique des fichiers (fichier temporaire + `fsync` + renommage), donc un échec ne laisse pas de données à moitié écrites.
- Un enregistrement endommagé est renommé en `*.json.corrupted` au lieu de disparaître silencieusement.
- La restauration de sauvegarde valide d'abord toutes les données puis modifie les fichiers ; en cas d'échec, un rollback est effectué.
- **Mise à jour automatique** : au démarrage à froid (builds release), l'app vérifie GitHub Releases ; une version plus récente
  ouvre une boîte avec les notes de version, le téléchargement APK dans l'app avec progression, puis l'installateur système.
  Une version rejetée n'est plus proposée. Les builds debug sautent la vérification.

---

## Écrans

| Écran | Objectif |
| --- | --- |
| **Moniteur** | Carte (déplacement et centrage libres), fréquence cardiaque, cadence, vitesse/allure actuelles, graphiques minute |
| **Entraînements** | Liste de plans, créer/éditer, partager un fichier de plan, démarrer un entraînement par intervalles, indications d'objectif, résumé final |
| **Historique** | Statistiques globales, enregistrements : résumé, fractions, zones, graphiques, carte, exportation GPX/FIT, capture galerie |
| **Réglages** | Capteurs, voix avec volume, langue, zones, entraînement avec métronome, affichage ; sauvegarde dans À propos |

La navigation est une barre inférieure à quatre onglets. Si les autorisations Bluetooth/localisation manquent au lancement,
une boîte avec les boutons Autoriser/Plus tard s'affiche.

---

## Configuration de l'appareil

- Android 8.0 (API 26) ou plus récent.
- **Bluetooth LE** est requis pour la ceinture cardiaque (`required="true"` dans le manifeste) :
  le store ne proposera pas l'app sur les appareils sans BLE ; le sideloading fonctionne quand même, simplement sans capteur.
- **GPS** est optionnel dans le manifeste : sans lui, la fréquence cardiaque et la cadence fonctionnent, mais pas d'allure, de vitesse,
  de trajet ni d'exportation GPX/FIT.
- **Accéléromètre** — pour la cadence ; sans lui, la cadence n'est simplement pas calculée.
- Une ceinture cardiaque avec le profil Heart Rate Service. ANT+ et protocoles propriétaires ne sont pas pris en charge.

---

## Installation

### APK prêt

```bash
# Windows
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Linux / macOS
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Lancez ensuite Rythme, accordez les autorisations et connectez la ceinture dans **Réglages → Capteurs et GPS → Capteur cardiaque**.

### Compilation dans Android Studio

1. Ouvrez le répertoire du projet dans Android Studio (Koala Feature Drop 2024.1.2 ou plus récent).
2. Attendez la synchronisation Gradle — SDK 36 sera récupéré automatiquement.
3. Lancez la configuration `app` sur un appareil Android 8.0+.

---

## Compilation depuis les sources

### Prérequis

| Composant | Version |
| --- | --- |
| JDK | 17 (requis — `sourceCompatibility`/`jvmTarget` 17) |
| Android SDK Platform | 36 |
| Android Gradle Plugin | 8.5.2 |
| Gradle | 8.9 (via wrapper) |
| Kotlin | 2.0.20 |
| Compose BOM | 2024.09.02 |

### Ligne de commande

```bash
# Chemin du SDK Android : fichier local.properties ou variable ANDROID_HOME
# local.properties est créé par Android Studio automatiquement et n'est pas dans git

# Windows
gradlew.bat assembleDebug

# Linux / macOS
./gradlew assembleDebug
```

APK prêt : `app/build/outputs/apk/debug/app-debug.apk`.

Autres commandes utiles :

```bash
gradlew.bat assembleRelease     # build release (R8 + shrink ; signature depuis env KEYSTORE_*)
gradlew.bat installDebug        # compiler et installer sur un appareil connecté
gradlew.bat clean               # nettoyer les artefacts
```

Builds release : minification R8 et shrink des ressources activés (`app/proguard-rules.pro` n'obfusque pas
les classes de l'app — les noms d'énumérations sont utilisés dans les réglages enregistrés). La signature vient des variables d'environnement
`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (secrets CI) ; sans elles, un APK non signé est construit.
La CI signe automatiquement quand le secret `KEYSTORE_BASE64` est défini.

---

## Tests

Le projet compte 56 fichiers de tests et 521 tests JVM (`app/src/test`, JUnit 4 + Robolectric) plus 8 tests instrumentés
(`app/src/androidTest`). Ils couvrent la logique vérifiable sans appareil : distance du trajet,
filtre qualité GPS et ruptures de segments, détecteur de pas et lissage, estimation de vitesse, parsing de la fréquence cardiaque,
zones de fréquence cardiaque, statistiques et fractions (y compris foulée moyenne et dénivelé), coloration du trajet par vitesse,
format météo et règles de requête, formats GPX/FIT, journal d'enregistrement, sauvegardes, coach vocal, métronome,
pause automatique, indications, navigation des réglages et choix de record pour les félicitations. Le code glue (moteurs, TTS, métronome, service au premier plan,
client BLE, ViewModels) est en plus couvert par des tests Robolectric dans le paquet `glue` ;
la couverture est rapportée par Kover (`koverXmlReport`/`koverHtmlReport`) : ~80 % des lignes hors UI
(~40 % avec l'UI).

```bash
# tous les tests
gradlew.bat testDebugUnitTest

# une classe
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest"

# un test
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest.kilometerSplitFreezesAndNewKmStarts"
```

Rapport HTML : `app/build/reports/tests/testDebugUnitTest/index.html`.

Les tests JVM utilisent la vraie bibliothèque `org.json`, donc aucun émulateur n'est requis.

Les tests instrumentés (`app/src/androidTest`, JUnit4 + `androidx.test` + test UI Compose) tournent sur un
émulateur/appareil : `gradlew.bat connectedDebugAndroidTest`. Rapport :
`app/build/reports/androidTests/connected`.

---

## Démarrage rapide

1. **Installez l'app** et lancez-la.
2. **Accordez les autorisations** dans la boîte de démarrage : Bluetooth et localisation. Les notifications peuvent être accordées plus tard.
3. **Connectez une ceinture cardiaque** : Réglages → Capteur cardiaque → Rechercher des capteurs. Assurez-vous que la ceinture est portée et humidifiée,
   Bluetooth activé. Choisissez l'appareil dans la liste.
4. **Vérifiez le moniteur** : onglet Moniteur. La ligne d'état montre l'état du capteur, la carte l'état du GPS ;
   en extérieur, attendez quelques secondes : l'enregistrement démarre après deux fixes GPS précis consécutifs.
5. **Enregistrement rapide** : le bouton Démarrer l'enregistrement en bas du moniteur démarre un enregistrement libre.
6. **Créez un entraînement** : onglet Entraînements → Créer un plan d'entraînement en bas → ajoutez blocs et intervalles.
7. **Démarrez-le** avec Démarrer : l'app confirme si certains capteurs sont indisponibles. Suivez les indications et la voix.
8. **Enregistrez** après la fin et ouvrez dans Historique : carte, graphiques, zones, exportation GPX/FIT, capture.
9. **Faites une sauvegarde** : Réglages → À propos → Sauvegarde → Créer une sauvegarde.

Astuce : pour un enregistrement fiable en arrière-plan, exemptez l'app de l'optimisation de batterie
(Réglages → À propos → Ajouter aux exceptions de batterie) et autorisez les notifications — sans elles, le
service au premier plan peut être arrêté par le système.

---

## Autorisations

| Autorisation | Pourquoi |
| --- | --- |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) | Trouver et connecter la ceinture |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (avant Android 12, `maxSdkVersion=30`) | Idem pour les anciennes versions |
| `ACCESS_FINE_LOCATION` | Trajet GPS, vitesse et allure ; aussi nécessaire pour le scan BLE avant Android 12 (`neverForLocation` pour les scans) |
| `ACCESS_COARSE_LOCATION` | Localisation approximative en repli |
| `POST_NOTIFICATIONS` | Notification persistante d'entraînement |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Fonctionnement en arrière-plan de l'entraînement |
| `REQUEST_INSTALL_PACKAGES` | Installer une mise à jour téléchargée (l'installateur système confirme) |
| `WAKE_LOCK` | Écran et processus éveillés pendant l'enregistrement |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Suggérer de désactiver l'économie de batterie agressive |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Enregistrer la capture PNG dans la galerie sur Android plus ancien |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Tuiles OpenStreetMap, température Open-Meteo, vérifications/téléchargements de mises à jour |

Les autorisations sont demandées au besoin : Bluetooth lors de la recherche d'un capteur, localisation au premier
démarrage d'enregistrement, notifications au démarrage du service d'entraînement.

---

## Structure du projet

```
rythm/
├── app/
│   ├── build.gradle.kts              # configuration du module, dépendances
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # autorisations, activité, service, FileProvider
│       │   ├── res/values*/strings.xml  # chaînes UI en ru/en/es/de/ja/fr/pt/it
│       │   └── java/com/example/pulse/
│       │       ├── MainActivity.kt        # point d'entrée, configuration osmdroid, encapsulation de locale
│       │       ├── PulseApplication.kt    # singletons des moteurs
│       │       ├── PulseEngine.kt         # fréquence cardiaque, cadence, GPS, graphiques, démo
│       │       ├── WorkoutEngine.kt       # machine à états d'entraînement par intervalles, enregistrement
│       │       ├── PulseViewModel.kt      # état moniteur/réglages
│       │       ├── WorkoutsViewModel.kt   # liste de plans, lancement, sauvegardes
│       │       ├── HistoryViewModel.kt    # historique, exportation GPX/FIT
│       │       ├── ble/                   # client BLE, parseur Heart Rate, modèles
│       │       ├── cadence/               # détecteur de pas, traqueur, lissage
│       │       ├── location/              # vitesse GPS, estimateur par déplacement, lissage
│       │       ├── weather/               # température actuelle d'Open-Meteo
│       │       ├── workout/               # plans, statistiques, enregistrement, zones, exportation
│       │       ├── voice/                 # TTS, logique d'indications, annonces kilométriques
│       │       ├── backup/                # format de sauvegarde ZIP et gestionnaire
│       │       ├── update/                # vérification GitHub Releases et téléchargement APK
│       │       ├── service/               # service au premier plan d'entraînement
│       │       ├── settings/              # SharedPreferences et réglages, langue de l'app
│       │       └── ui/                    # écrans Compose, carte, graphiques, thème
│       └── test/java/com/example/pulse/   # tests JVM incl. tests Robolectric glue
├── gradle/wrapper/                       # Gradle 8.9
├── build.gradle.kts                     # versions des plugins
├── settings.gradle.kts                  # rootProject.name = "Pulse"
└── gradlew, gradlew.bat
```

---

## Architecture

- **Un module** `:app`, aucun module de bibliothèque, framework DI ou bibliothèque de navigation.
- **Moteurs au scope application** (`PulseEngine`, `WorkoutEngine`) créés paresseusement dans
  `PulseApplication` et gardant l'état dans `StateFlow`. Les écrans y accèdent via les ViewModels, donc l'enregistrement
  n'est pas interrompu par la recréation de l'UI.
- **ViewModels** fins : ils collectent les Flows, traitent les actions utilisateur, coordonnent exportation/sauvegardes.
- **UI Compose** sans layouts XML : la navigation est un `when` sur l'onglet sélectionné, l'état d'écran survit
  via `rememberSaveable` / `SaveableStateHolder`.
- **Stockage** — ni Room ni base de données : `SharedPreferences` pour les réglages, fichiers JSON dans le répertoire interne
  pour les plans et enregistrements.
- **La logique pure est extraite dans des classes sans Android** (`SpeedSmoother`, `CadenceSmoother`, `StepDetector`,
  `WorkoutStats`, `HrZones`, `GpxExport`, `FitExport`, `AutoPauseLogic`, `IntervalCountdownLogic`,
  `VoiceCoachLogic`, `InZonePraiseLogic`, `GoalRecoveryLogic`, `CadenceMetronomeLogic`,
  `KilometerAnnouncement`), couverte par des tests JVM ordinaires. Les modèles de formulations localisés sont passés en paramètres data-class avec des valeurs russes
  par défaut, donc les valeurs par défaut continuent de fonctionner dans les tests.

---

## Données enregistrées et formats

Toutes les données vivent dans le répertoire interne de l'app (`filesDir`) et ne sont jamais envoyées nulle part.

### Enregistrements d'entraînement

`filesDir/recordings/workout_<yyyyMMdd_HHmmss_SSS>.json` :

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

- `t` — millisecondes depuis le début de l'entraînement ;
- `hr` — bpm ; `cadence` — pas/min ; `speedKmh` — km/h ; `ts` — instant absolu de l'échantillon ;
- `tempC` — température de l'air, °C : capteur du téléphone, ou Open-Meteo via GPS (une fois au premier fix précis,
  puis toutes les 15 minutes) ;
- `altM` — altitude, m : baromètre, ou altitude GPS sans baromètre ;
- `lat`/`lon` — coordonnées (avec GPS) ;
- les champs manquants sont omis, non écrits comme `null` ; les anciens enregistrements sans `cadence`/`tempC` se lisent toujours.

À côté d'un enregistrement se trouve `<nom>.accel.csv` — échantillons bruts de l'accéléromètre (~50 Hz) pour le diagnostic de cadence.
Il ne fait pas partie des sauvegardes ; un enregistrement sans lui reste entièrement fonctionnel.

### Journal d'un entraînement inachevé

`filesDir/recordings/pending/<startedAtMillis>/` : `meta.json`, `samples.jsonl` (ajouté par échantillon,
avec `fsync` périodique), `accel.csv`. Au lancement, ils deviennent des enregistrements normaux ; les vides sont supprimés,
les corrompus sont renommés en `*.json.corrupted`.

### Plans d'entraînement

`filesDir/workouts.json` — un tableau JSON d'entraînements avec blocs et intervalles.
Types d'objectif : `hr` (bpm min/max), `pace` (s/km min/max), `speed` (km/h min/max).
Un intervalle sans `durationSeconds` dure jusqu'à l'appui sur le bouton. Les plans importés sont validés
sémantiquement (blocs/intervalles non vides, répétitions 1..99, plages d'objectif finies et ordonnées) et rejetés sinon.
Un plan de démonstration est créé au premier lancement.

### Sauvegarde

Créée via la boîte de sauvegarde du système ; trois types : complète, réglages uniquement, entraînements uniquement.
Le ZIP contient `manifest.json`, `settings.json`, `workouts.json` et `recordings/*.json`.
La composition est détectée à partir des fichiers présents, pas seulement du champ `scope`. La restauration valide tout le JSON
d'abord, remplace plans/réglages si présents, ajoute les enregistrements d'historique (en sautant les fichiers de même nom) et fait un rollback en cas d'échec.
Limites de sécurité : au plus 5000 entrées et 128 Mo décompressés, plafonds par entrée
(manifest 64 Ko, réglages 1 Mo, plans 16 Mo, enregistrement 32 Mo), aucun chemin absolu, `..` ni antislash.
La restauration est bloquée pendant qu'un entraînement est en cours.

### Exportation

- **GPX 1.1** — uniquement avec coordonnées. Coordonnées et heure toujours écrites ; fréquence cardiaque (`gpxtpx:hr`),
  cadence (`gpxtpx:cad`, en rpm), température (`gpxtpx:atemp`), altitude (`ele`) et vitesse
  (`gpxtpx:spd`, m/s) sont choisies dans Réglages → À propos → Sauvegarde → Exportation GPX.
- **FIT** — fichier binaire avec en-tête valide (signature `.FIT`, CRC) et l'ensemble de messages de base :
  `file_id`, événements start/stop, `record` par échantillon (timestamps strictement croissants), `lap` et `session`.
- **CSV** — échantillons bruts de l'accéléromètre, quand ils sont enregistrés (~5–6 Mo par heure).
- **Plan d'entraînement (JSON)** — bouton Partager dans la liste des entraînements ; importé via Réglages → À propos → Sauvegarde.
- **PNG** — capture du résumé enregistrée dans la galerie via `MediaStore` (Android 10+ : Images/Rythme).

Les fichiers d'exportation sont écrits dans `cacheDir/exports/` avec des noms assainis et partagés via `FileProvider`.

### Vérification des mises à jour

Au démarrage à froid (builds release uniquement), l'app interroge `api.github.com/repos/Gavabkv/rythm/releases/latest`,
compare l'étiquette à la version installée et, si elle est plus récente et non rejetée auparavant, propose un téléchargement dans l'app
de l'APK de la release suivi de l'installateur système.

---

## Technologies

- **Kotlin 2.0.20**, JDK 17, Gradle 8.9, AGP 8.5.2.
- **Jetpack Compose** + Material 3 (`compose-bom 2024.09.02`), `material-icons-extended`.
- **AndroidX** : `core-ktx`, `activity-compose`, `lifecycle-viewmodel-compose`,
  `lifecycle-runtime-compose`.
- **Coroutines / Flow** : `StateFlow` pour l'état, `SupervisorJob` pour les moteurs.
- **osmdroid 6.1.20** — carte OpenStreetMap ; tuiles en cache dans `cacheDir`.
- **Bluetooth LE / GATT** — ceinture cardiaque.
- **SensorManager** — cadence accéléromètre, dénivelé baromètre, température de l'air.
- **HttpURLConnection + org.json** — température Open-Meteo et vérifications de releases GitHub.
- **LocationManager (GPS)** — vitesse, allure, trajet.
- **TextToSpeech** dans la langue choisie de l'app — coach vocal.
- **SoundPool** — métronome de cadence.
- **SharedPreferences + org.json** — réglages et données ; ni Room, Retrofit ni Firebase.

---

## Confidentialité

- Aucune inscription, compte, analyse, publicité ni traçage.
- Les données d'entraînement, réglages et enregistrements ne quittent jamais l'appareil ; le réseau sert uniquement aux
  tuiles OpenStreetMap, à la température Open-Meteo (coordonnées arrondies à ~11 m, sans identifiants),
  et aux vérifications/téléchargements de mises à jour GitHub.
- Sauvegardes et exportations sont créées uniquement sur action explicite de l'utilisateur, enregistrées là où il choisit.
- L'installation des données vocales pour la langue choisie est effectuée par le moteur TTS du système à votre demande.

---

## Limites

- Seul le **BLE Heart Rate Service** est pris en charge ; ni ANT+ ni protocoles propriétaires.
- **Une** ceinture cardiaque à la fois.
- La cadence est calculée via l'**accéléromètre du téléphone** : la précision dépend de la façon de porter le téléphone.
- La carte nécessite le téléchargement de tuiles ; l'utilisation hors ligne est limitée aux tuiles en cache.
- Aucune synchronisation entre appareils ni comptes cloud.
- **Température de l'air** : le capteur matériel est rare (les émulateurs renvoient des déchets qui sont écartés),
  donc Open-Meteo est généralement utilisé ; il n'est demandé que sur un fix GPS précis (à 50 m près),
  au plus toutes les 15 minutes ; sans réseau/GPS, il affiche « — ».
- **Dénivelé** : sans baromètre, l'altitude GPS est plus bruitée ; les pas de moins de 3 m sont ignorés et
  les sauts de plus de 30 m écartés, donc les sorties plates affichent un dénivelé proche de zéro plutôt que des valeurs exactes.
- La signature release vient des variables d'environnement `KEYSTORE_*` ; sans elles, l'APK release n'est pas signé.
  La minification R8 tourne en mode garder-les-classes-de-l'app (les noms d'énumérations sont utilisés dans les réglages enregistrés).
- L'exportation FIT est écrite à la main avec l'ensemble de messages de base ; les champs optionnels étendus ne sont pas écrits.
- Les séparateurs décimaux dans les nombres restent des virgules dans toutes les langues (lisibles par TTS ; délibéré).
- Les changements de langue s'appliquent à l'UI à la prochaine recréation d'activité (immédiatement quand choisis dans les réglages)
  et à la synthèse vocale immédiatement.

---

## TODO

Améliorations prévues. Les éléments marqués comme implémentés nécessitent une vérification sur appareil et des tests.

---

## Développement

### Style de code

- Kotlin, style officiel, indentation de 4 espaces.
- Les chaînes visibles par l'utilisateur vivent dans `res/values*/strings.xml` (8 locales) ; les modèles vocaux sont
  des data classes avec des valeurs russes par défaut, les valeurs localisées construites dans `AppSettings` depuis les ressources.
- Logique lourde et mathématiques dans des classes séparées sans `Context` — faciles à tester.
- Ne jamais bloquer le thread principal : opérations fichiers sur `Dispatchers.IO` ou un exécuteur dédié.
- Les fichiers JSON sont écrits uniquement via `atomicWrite` (fichier temporaire + fsync + renommage).
- Les commentaires expliquent le « pourquoi », pas le « quoi ».

### Ajouter une petite fonctionnalité

1. Logique — dans une classe séparée de son paquet (`workout`, `location`, `voice`, ...) avec des entrées pures.
2. Test — dans `app/src/test/java/com/example/pulse`, JUnit 4 + `org.json`.
3. État — dans `PulseEngine` / `WorkoutEngine` comme `StateFlow` (s'il survit à un écran).
4. UI — dans `com.example.pulse.ui`, en collectant via `collectAsStateWithLifecycle`.
5. Nouvelles chaînes — ajouter les clés à tous les fichiers `values*/strings.xml` (garder des ensembles de clés identiques).

### Commandes utiles

```bash
gradlew.bat testDebugUnitTest      # tests
gradlew.bat lintDebug              # Android Lint
gradlew.bat assembleDebug          # APK debug
gradlew.bat installDebug           # compiler et installer sur un appareil
```

### Débogage sans matériel

Activez le mode démo (Réglages → À propos → toucher la version 10 fois), puis « Mode démo sans capteur » :
la vraie ceinture est déconnectée et la fréquence cardiaque (et la cadence sans accéléromètre) sont générées.
Quitter le mode démo réinitialise les données et tente de reconnecter le capteur enregistré.

---

## Licence

Publié sous la [licence MIT](LICENSE).
