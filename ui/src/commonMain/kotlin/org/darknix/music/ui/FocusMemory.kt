package org.darknix.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Le focus d'un écran : l'élément choisi en dernier, à retrouver au retour.
 * Tant que la mémoire est « armée », l'élément attendu demande le focus dès qu'il apparaît.
 */
internal class FocusMemory {
    var saved: String? = null
        private set
    var armed by mutableStateOf(true)
        private set

    fun wants(
        key: String,
        isDefault: Boolean,
    ): Boolean = armed && (saved == key || (saved == null && isDefault))

    fun focused(key: String) {
        saved = key
        armed = false
    }

    /** L'écran revient à l'affichage, ou son contenu est remplacé. */
    fun arm() {
        armed = true
    }

    /** Donne le focus à [key] dès qu'il est affiché. */
    fun moveTo(key: String) {
        saved = key
        armed = true
    }

    /** Oublie le choix : l'élément par défaut reprend la main. */
    fun reset() {
        saved = null
        armed = true
    }
}
