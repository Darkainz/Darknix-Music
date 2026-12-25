package org.darknix.music.ui

import androidx.compose.runtime.Composable

// Pas de clavier à l'écran ; et la saisie directe (accents compris) a besoin de la session ouverte.
internal actual val keyboardOpensOnFocus: Boolean = true

@Composable
internal actual fun isTelevision(): Boolean = false

// Une télé ne tourne pas sous Windows.
@Composable
internal actual fun KeepScreenOn() = Unit
