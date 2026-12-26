package org.darknix.music.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.KeyEvent
import java.util.Locale

// Pas de clavier à l'écran ; et la saisie directe (accents compris) a besoin de la session ouverte.
internal actual val keyboardOpensOnFocus: Boolean = true

@Composable
internal actual fun isTelevision(): Boolean = false

internal actual fun KeyEvent.isFromSoftKeyboard(): Boolean = false

/** La locale d'avant le premier choix de langue ; null tant que celle du système est en place. */
private var systemLocale: Locale? = null

@Composable
internal actual fun ApplyLanguage(language: AppLanguage) = applyLanguage(language)

internal fun applyLanguage(language: AppLanguage) {
    val tag = language.tag
    if (tag != null) {
        if (systemLocale == null) systemLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(tag))
    } else {
        systemLocale?.let { Locale.setDefault(it) }
        systemLocale = null
    }
}

// Une télé ne tourne pas sous Windows.
@Composable
internal actual fun KeepScreenOn() = Unit
