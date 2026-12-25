# Darknix Music

[English](#english) · [Français](#français)

## English

A free music player (GPL-3.0) for Android phones, Android TV and Windows.

**Warning:** the application uses YouTube Music outside its terms of service. It may stop working at any time, and the project may be asked to remove it.

Status: project skeleton only. It does not play music yet.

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

État : squelette du projet seulement. Elle ne joue pas encore de musique.

### Compiler

Prérequis : un JDK récent (celui d'Android Studio convient) et le SDK Android (`ANDROID_HOME` ou `local.properties`).

```
./gradlew :app-android:assembleDebug   # APK pour téléphone et TV
./gradlew :app-windows:run             # application de bureau
./gradlew test allTests ktlintCheck    # tests (tous les modules) et style du code
```
