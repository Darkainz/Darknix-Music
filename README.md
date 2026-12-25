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
- Needs Android 8 or later; on Windows, VLC (64-bit) must be installed.

### What leaves your device

- Searches, pages, covers and audio are requested from YouTube and Google.
- **Lyrics:** only while the Lyrics tab is shown, the app sends LRCLIB the title, artist, album (when known) and duration of the track being played, with its name and version (`DarknixMusic/0.1.0`). As with any request, LRCLIB sees your IP address. No account and no device identifier are sent.
- **Android backup:** the app does not turn off Android's backup. If backup is enabled on your device, your favorites, playlists and listening history may be copied to your Google account, and restored after a reinstall. To avoid this, turn backup off in Android's settings.
- On Windows, the library stays in `%APPDATA%\Darknix Music`.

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
- Demande Android 8 ou plus ; sous Windows, VLC (64 bits) doit être installé.

### Ce qui quitte votre appareil

- Recherches, pages, pochettes et son sont demandés à YouTube et à Google.
- **Paroles :** seulement tant que l'onglet Paroles est affiché, l'application envoie à LRCLIB le titre, l'artiste, l'album (s'il est connu) et la durée du titre joué, avec son nom et sa version (`DarknixMusic/0.1.0`). Comme pour toute requête, LRCLIB voit votre adresse IP. Aucun compte ni identifiant de l'appareil n'est envoyé.
- **Sauvegarde Android :** l'application ne désactive pas la sauvegarde d'Android. Si elle est activée sur votre appareil, vos favoris, playlists et votre historique d'écoute peuvent être copiés dans votre compte Google, puis restaurés après une réinstallation. Pour l'éviter, désactivez la sauvegarde dans les réglages d'Android.
- Sous Windows, la bibliothèque reste dans `%APPDATA%\Darknix Music`.

Le projet n'a aucun serveur et ne collecte aucune télémétrie. Sur Android, désinstaller efface la bibliothèque locale.

### Compiler

Prérequis : un JDK récent (celui d'Android Studio convient) et le SDK Android (`ANDROID_HOME` ou `local.properties`).

```
./gradlew :app-android:assembleDebug   # APK pour téléphone et TV
./gradlew :app-windows:run             # application de bureau
./gradlew test allTests ktlintCheck    # tests (tous les modules) et style du code
```
