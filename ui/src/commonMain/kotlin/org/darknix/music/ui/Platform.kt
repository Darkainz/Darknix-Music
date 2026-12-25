package org.darknix.music.ui

import androidx.compose.runtime.Composable

/** Faux sur Android : le clavier à l'écran ne s'ouvre que sur demande (OK ou toucher). */
internal expect val keyboardOpensOnFocus: Boolean

/** Sur une télé, seule la télécommande sert : le focus doit toujours pouvoir être donné. */
@Composable
internal expect fun isTelevision(): Boolean

/** Tant qu'il est affiché, l'écran ne s'éteint pas et l'économiseur ne démarre pas (Android seulement). */
@Composable
internal expect fun KeepScreenOn()
