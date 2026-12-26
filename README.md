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

### Build

Requirements: a recent JDK (the one bundled with Android Studio works) and the Android SDK (`ANDROID_HOME` or `local.properties`).

```
./gradlew :app-android:assembleDebug   # APK for phone and TV
./gradlew :app-windows:run             # desktop application
./gradlew test allTests ktlintCheck    # tests (all modules) and code style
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

### Compiler

Prérequis : un JDK récent (celui d'Android Studio convient) et le SDK Android (`ANDROID_HOME` ou `local.properties`).

```
./gradlew :app-android:assembleDebug   # APK pour téléphone et TV
./gradlew :app-windows:run             # application de bureau
./gradlew test allTests ktlintCheck    # tests (tous les modules) et style du code
```
