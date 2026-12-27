# Darknix Music

[English](#english) · [Français](#français)

## English

A free music player (GPL-3.0) for Android phones, Android TV and Windows.

**Warning:** the application uses YouTube Music outside its terms of service. It may stop working at any time, and the project may be asked to remove it.

Status: in development, no published release yet. You build it yourself.

### What it does

- Searches songs, albums, artists and playlists, and plays them with a queue that continues with related tracks. On Android, playback goes on in the background.
- Uses YouTube Music first. Where it is not available, ordinary YouTube videos are used, and some albums or tracks may be missing.
- Keeps favorites, the last 100 tracks played (you can clear them) and your own playlists on the device, without any account.
- Shows synced lyrics from [LRCLIB](https://lrclib.net) when they exist. They can be slightly off.
- Works with a TV remote. English and French.
- Settings: interface language (system, English or French) and audio quality (high, or data saver).
- Says when a new version is published (see below).
- On TV, you can type a search from your phone (see below).
- Needs Android 8 or later; on Windows, VLC (64-bit) must be installed.

### New versions

At most once a day, when it starts or comes back to the screen, the app asks GitHub for the latest published release. If it is newer than yours, the app shows its number and the address of the release page. Nothing is downloaded or installed. Without network, or when there is no release, it says nothing. You can turn the check off in Settings.

### Typing from your phone (TV)

The TV search screen shows a QR code. Scan it with a phone on the same local network, type your search and send it: the TV runs it. If the scan fails, type the address shown under the code.

- The TV opens a small web page only while this screen is shown and the app is in the foreground, on its local network address. Nothing goes through the Internet.
- The address holds a random code that works for one text, of 200 characters at most.
- The connection is plain HTTP, not encrypted: someone listening on your network can read the code and the text. Do not use it on a network you do not trust, and do not type a password there.
- A VPN, a guest network or client isolation on the router can block the phone. The TV remote still works.

The QR code is drawn with [QR Code generator](https://www.nayuki.io/page/qr-code-generator-library) by Project Nayuki (MIT license).

### What leaves your device

- Searches, pages, covers and audio are requested from YouTube and Google.
- **Lyrics:** only while the Lyrics tab is shown, the app sends LRCLIB the title, artist, album (when known) and duration of the track being played, with its name, version and project address. As with any request, LRCLIB sees your IP address. No account and no device identifier are sent.
- **New versions:** unless turned off in Settings, the app asks `api.github.com` for the latest release at most once a day, sending its name, version and project address. GitHub sees your IP address. No token and no identifier are sent.
- **Android backup:** the app does not turn off Android's backup. If backup is enabled on your device, your favorites, playlists, listening history and settings may be copied to your Google account, and restored after a reinstall. To avoid this, turn backup off in Android's settings.
- On Windows, the library and the settings stay in `%APPDATA%\Darknix Music`.

The project runs no server and collects no telemetry. Uninstalling on Android deletes the local library.

### Install

No release is published yet: these steps apply to packages you built yourself (see Build) or that someone you trust built and gave you. There is no Play Store version.

**Android phone.** Copy the APK to the phone and open it. Android asks you to allow the app you opened it from (browser or file manager) to install unknown apps.

**Android TV.** The same APK serves the TV. Either put it on a USB stick and open it with a file manager installed on the TV (allow that file manager to install unknown apps), or, with debugging turned on in the TV's developer options, run `adb install` with the APK file from a computer.

**Coming from a debug build.** A release APK is signed with another key, so Android refuses to install it over a debug build. Uninstall the debug build once, then install. Uninstalling deletes your favorites, playlists, history and settings.

**Windows (64-bit).** Install [VLC](https://www.videolan.org/) (64-bit) first: it is not included, and nothing plays without it. Then use one of the two:

- the installer, `.exe` or `.msi` (they install the same application, pick either): run it. It installs for your user only and adds Start menu and desktop shortcuts;
- the portable zip: extract it anywhere and run `Darknix Music.exe` in the `Darknix Music` folder.

The Windows packages are not code signed, so SmartScreen is likely to show "Windows protected your PC". If you trust where the file comes from and its SHA-256 matches, choose "More info", then "Run anyway".

**Check a download.** Compare the SHA-256 of the file with the one given by whoever built it, ideally through another channel. They must be identical.

```
Get-FileHash -Algorithm SHA256 <file>   # Windows PowerShell
sha256sum <file>                        # Linux, or Git Bash
```

### Where your data lives

- Android: in the application's private storage (see also Android backup above). Uninstalling deletes it.
- Windows, installed or portable: in `%APPDATA%\Darknix Music`. Uninstalling or deleting the program folder does not remove it; delete that folder to erase your data.

### Licences

Darknix Music is under GPL-3.0 (see `LICENSE`). Settings > Licences lists the components shipped with the application and their texts. This software is based in part on the work of the Independent JPEG Group. The Windows packages include an OpenJDK runtime (Eclipse Temurin 17, GPL-2.0 with Classpath Exception); its notices are in the `runtime\legal` folder of the application, and its source is at [adoptium/jdk17u](https://github.com/adoptium/jdk17u).

### Build

Requirements: a recent JDK (the one bundled with Android Studio works) and the Android SDK (`ANDROID_HOME` or `local.properties`).

```
./gradlew :app-android:assembleDebug   # APK for phone and TV
./gradlew :app-windows:run             # desktop application
./gradlew test allTests ktlintCheck    # tests (all modules) and code style
```

#### Packages

The version is written once, `darknix.version` in `gradle.properties`.

**Signing key (once).** An APK must be signed to be installed. Create your own key with the JDK's `keytool`, outside the repository; it asks for the password and your details interactively, so the password does not end up in a script or in the shell history. **Those details are public**: they go into the certificate inside every APK you hand out, where anyone can read them. Answer with a project name (for example `Darknix Music`), not your own name or city:

```
keytool -genkeypair -v -keystore <path/outside/the/repository/darknix.jks> -alias darknix -keyalg RSA -keysize 4096 -validity 10000
```

Keep a copy of the file and the password in a safe place: without them, you cannot update an installed application. Never commit them.

**Signed APK.** Set the four values as environment variables (or as Gradle properties in the `gradle.properties` of your Gradle user folder, where they are stored in clear text; never in this repository). `DARKNIX_KEYSTORE` is an absolute path. With the key created above, the key password is the same as the keystore password. In PowerShell 7:

```
$env:DARKNIX_KEYSTORE = "<absolute path to darknix.jks>"
$env:DARKNIX_KEY_ALIAS = "darknix"
$env:DARKNIX_KEYSTORE_PASSWORD = Read-Host "Password" -MaskInput
$env:DARKNIX_KEY_PASSWORD = $env:DARKNIX_KEYSTORE_PASSWORD
./gradlew :app-android:assembleRelease
```

The result is `app-android/build/outputs/apk/release/app-android-release.apk`; `apksigner verify --print-certs` (Android SDK build tools) checks its signature. With none of the four values, the build gives `app-android-release-unsigned.apk`, which cannot be installed; with only some of them, it stops.

**Windows packages.** Build them on Windows, with a Temurin (Adoptium) 17 JDK installed, whose runtime goes into the package. The first MSI build downloads WiX 3.11.

```
./gradlew :app-windows:packageMsi          # app-windows/build/compose/binaries/main/msi/
./gradlew :app-windows:packageExe          # app-windows/build/compose/binaries/main/exe/
./gradlew :app-windows:packagePortableZip  # app-windows/build/compose/binaries/main/portable/
```

## Français

Un lecteur de musique libre (GPL-3.0) pour téléphone Android, Android TV et Windows.

**Attention :** l'application utilise YouTube Music hors de ses conditions d'utilisation. Elle peut cesser de fonctionner à tout moment, et son retrait peut être demandé.

État : en développement, aucune version publiée pour l'instant. On la compile soi-même.

### Ce qu'elle fait

- Cherche des titres, albums, artistes et playlists, et les joue avec une file d'attente qui continue avec des titres proches. Sur Android, la lecture continue en arrière-plan.
- Utilise d'abord YouTube Music. Là où il n'est pas disponible, ce sont des vidéos YouTube ordinaires, et des albums ou des titres peuvent manquer.
- Garde sur l'appareil, sans compte, les favoris, les 100 derniers titres écoutés (effaçables) et vos playlists.
- Affiche les paroles synchronisées de [LRCLIB](https://lrclib.net) quand elles existent. Un léger décalage reste possible.
- Se pilote à la télécommande. Français et anglais.
- Réglages : langue de l'interface (système, anglais ou français) et qualité audio (haute, ou économie de données).
- Signale la publication d'une nouvelle version (voir ci-dessous).
- Sur la télé, on peut taper une recherche depuis son téléphone (voir ci-dessous).
- Demande Android 8 ou plus ; sous Windows, VLC (64 bits) doit être installé.

### Nouvelles versions

Une fois par jour au plus, à son démarrage ou à son retour à l'écran, l'application demande à GitHub la dernière version publiée. Si elle est plus récente que la vôtre, son numéro et l'adresse de la page de la version sont affichés. Rien n'est téléchargé ni installé. Sans réseau, ou sans version publiée, rien n'est dit. La vérification se désactive dans les réglages.

### Taper depuis son téléphone (TV)

L'écran de recherche de la télé affiche un QR code. Scannez-le avec un téléphone du même réseau local, tapez votre recherche et envoyez-la : la télé la lance. Si le scan échoue, tapez l'adresse affichée sous le code.

- La télé n'ouvre une petite page web que tant que cet écran est affiché et l'application au premier plan, sur son adresse du réseau local. Rien ne passe par Internet.
- L'adresse contient un code aléatoire qui sert pour un seul texte, de 200 caractères au plus.
- La liaison est en HTTP simple, non chiffrée : quelqu'un qui écoute votre réseau peut lire le code et le texte. Ne l'utilisez pas sur un réseau douteux, et n'y tapez pas de mot de passe.
- Un VPN, un réseau invité ou l'isolation des appareils par la box peuvent bloquer le téléphone. La télécommande reste utilisable.

Le QR code est dessiné avec [QR Code generator](https://www.nayuki.io/page/qr-code-generator-library), de Project Nayuki (licence MIT).

### Ce qui quitte votre appareil

- Recherches, pages, pochettes et son sont demandés à YouTube et à Google.
- **Paroles :** seulement tant que l'onglet Paroles est affiché, l'application envoie à LRCLIB le titre, l'artiste, l'album (s'il est connu) et la durée du titre joué, avec son nom, sa version et l'adresse du projet. Comme pour toute requête, LRCLIB voit votre adresse IP. Aucun compte ni identifiant de l'appareil n'est envoyé.
- **Nouvelles versions :** sauf si c'est désactivé dans les réglages, l'application demande à `api.github.com` la dernière version au plus une fois par jour, en envoyant son nom, sa version et l'adresse du projet. GitHub voit votre adresse IP. Aucun jeton ni identifiant n'est envoyé.
- **Sauvegarde Android :** l'application ne désactive pas la sauvegarde d'Android. Si elle est activée sur votre appareil, vos favoris, playlists, historique d'écoute et réglages peuvent être copiés dans votre compte Google, puis restaurés après une réinstallation. Pour l'éviter, désactivez la sauvegarde dans les réglages d'Android.
- Sous Windows, la bibliothèque et les réglages restent dans `%APPDATA%\Darknix Music`.

Le projet n'a aucun serveur et ne collecte aucune télémétrie. Sur Android, désinstaller efface la bibliothèque locale.

### Installer

Aucune version n'est publiée pour l'instant : ces étapes valent pour des paquets que vous avez compilés (voir Compiler) ou qu'une personne de confiance a compilés et vous a donnés. Il n'y a pas de version sur le Play Store.

**Téléphone Android.** Copiez l'APK sur le téléphone et ouvrez-le. Android demande d'autoriser l'application depuis laquelle vous l'ouvrez (navigateur ou gestionnaire de fichiers) à installer des applications inconnues.

**Android TV.** Le même APK sert à la télé. Mettez-le sur une clé USB et ouvrez-le avec un gestionnaire de fichiers installé sur la télé (autorisez-le à installer des applications inconnues), ou bien, le débogage étant activé dans les options pour les développeurs de la télé, lancez `adb install` avec le fichier APK depuis un ordinateur.

**Si vous aviez une version debug.** L'APK release est signé avec une autre clé : Android refuse de l'installer par-dessus une version debug. Désinstallez la version debug une fois, puis installez. La désinstallation efface vos favoris, playlists, historique et réglages.

**Windows (64 bits).** Installez d'abord [VLC](https://www.videolan.org/) (64 bits) : il n'est pas inclus, et rien ne se lit sans lui. Puis au choix :

- l'installateur, `.exe` ou `.msi` (ils installent la même application, au choix) : lancez-le. Il installe pour votre seul compte et ajoute des raccourcis au menu Démarrer et sur le bureau ;
- le zip portable : décompressez-le où vous voulez et lancez `Darknix Music.exe` dans le dossier `Darknix Music`.

Les paquets Windows ne sont pas signés : SmartScreen affichera probablement « Windows a protégé votre ordinateur ». Si vous faites confiance à la provenance du fichier et que son SHA-256 correspond, choisissez « Informations complémentaires », puis « Exécuter quand même ».

**Vérifier un téléchargement.** Comparez le SHA-256 du fichier avec celui donné par la personne qui l'a compilé, de préférence par un autre canal. Les deux doivent être identiques.

```
Get-FileHash -Algorithm SHA256 <fichier>   # PowerShell sous Windows
sha256sum <fichier>                        # Linux, ou Git Bash
```

### Où sont vos données

- Android : dans l'espace privé de l'application (voir aussi la sauvegarde Android ci-dessus). La désinstallation les efface.
- Windows, version installée ou portable : dans `%APPDATA%\Darknix Music`. Désinstaller ou supprimer le dossier du programme ne l'efface pas ; supprimez ce dossier pour effacer vos données.

### Licences

Darknix Music est sous GPL-3.0 (voir `LICENSE`). Réglages > Licences liste les composants livrés avec l'application et leurs textes. Ce logiciel repose en partie sur le travail de l'Independent JPEG Group (« this software is based in part on the work of the Independent JPEG Group »). Les paquets Windows contiennent un environnement OpenJDK (Eclipse Temurin 17, GPL-2.0 avec exception Classpath) ; ses notices sont dans le dossier `runtime\legal` de l'application, et ses sources sur [adoptium/jdk17u](https://github.com/adoptium/jdk17u).

### Compiler

Prérequis : un JDK récent (celui d'Android Studio convient) et le SDK Android (`ANDROID_HOME` ou `local.properties`).

```
./gradlew :app-android:assembleDebug   # APK pour téléphone et TV
./gradlew :app-windows:run             # application de bureau
./gradlew test allTests ktlintCheck    # tests (tous les modules) et style du code
```

#### Paquets

La version est écrite à un seul endroit, `darknix.version` dans `gradle.properties`.

**Clé de signature (une fois).** Un APK doit être signé pour être installé. Créez votre propre clé avec `keytool` (fourni avec le JDK), hors du dépôt ; il demande le mot de passe et vos informations de façon interactive, le mot de passe ne finit donc ni dans un script ni dans l'historique du terminal. **Ces informations sont publiques** : elles sont inscrites dans le certificat de chaque APK distribué, où tout le monde peut les lire. Répondez avec un nom de projet (par exemple `Darknix Music`), pas votre nom ni votre ville :

```
keytool -genkeypair -v -keystore <chemin/hors/du/depot/darknix.jks> -alias darknix -keyalg RSA -keysize 4096 -validity 10000
```

Gardez une copie du fichier et du mot de passe en lieu sûr : sans eux, impossible de mettre à jour une application installée. Ne les ajoutez jamais au dépôt.

**APK signé.** Définissez les quatre valeurs en variables d'environnement (ou en propriétés Gradle dans le `gradle.properties` de votre dossier utilisateur Gradle, où elles sont écrites en clair ; jamais dans ce dépôt). `DARKNIX_KEYSTORE` est un chemin absolu. Avec la clé créée ci-dessus, le mot de passe de la clé est le même que celui du magasin de clés. Dans PowerShell 7 :

```
$env:DARKNIX_KEYSTORE = "<chemin absolu de darknix.jks>"
$env:DARKNIX_KEY_ALIAS = "darknix"
$env:DARKNIX_KEYSTORE_PASSWORD = Read-Host "Mot de passe" -MaskInput
$env:DARKNIX_KEY_PASSWORD = $env:DARKNIX_KEYSTORE_PASSWORD
./gradlew :app-android:assembleRelease
```

Le résultat est `app-android/build/outputs/apk/release/app-android-release.apk` ; `apksigner verify --print-certs` (outils de compilation du SDK Android) vérifie sa signature. Sans aucune des quatre valeurs, la compilation donne `app-android-release-unsigned.apk`, qui ne s'installe pas ; avec une partie seulement, elle s'arrête.

**Paquets Windows.** À compiler sous Windows, avec un JDK Temurin (Adoptium) 17 installé, dont l'environnement d'exécution est mis dans le paquet. La première compilation du MSI télécharge WiX 3.11.

```
./gradlew :app-windows:packageMsi          # app-windows/build/compose/binaries/main/msi/
./gradlew :app-windows:packageExe          # app-windows/build/compose/binaries/main/exe/
./gradlew :app-windows:packagePortableZip  # app-windows/build/compose/binaries/main/portable/
```
