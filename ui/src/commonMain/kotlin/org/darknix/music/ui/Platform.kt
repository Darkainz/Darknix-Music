package org.darknix.music.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.KeyEvent

/** Faux sur Android : le clavier à l'écran ne s'ouvre que sur demande (OK ou toucher). */
internal expect val keyboardOpensOnFocus: Boolean

/** Sur une télé, seule la télécommande sert : le focus doit toujours pouvoir être donné. */
@Composable
internal expect fun isTelevision(): Boolean

/** La valeur d'[isTelevision], donnée par [App] à toute l'interface : la disposition en dépend. */
internal val LocalTelevision = staticCompositionLocalOf { false }

/** Vrai si la touche vient du clavier à l'écran et non de la télécommande ou d'un clavier branché. */
internal expect fun KeyEvent.isFromSoftKeyboard(): Boolean

/**
 * Fait de [language] la langue par défaut du processus, d'où les textes de l'interface sont tirés.
 * À appeler avant de composer ces textes.
 */
@Composable
internal expect fun ApplyLanguage(language: AppLanguage)

/** Tant qu'il est affiché, l'écran ne s'éteint pas et l'économiseur ne démarre pas (Android seulement). */
@Composable
internal expect fun KeepScreenOn()
