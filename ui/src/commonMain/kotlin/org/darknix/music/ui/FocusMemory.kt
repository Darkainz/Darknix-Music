package org.darknix.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester

/**
 * Le focus d'un écran : l'élément choisi en dernier, à retrouver au retour.
 * Tant que la mémoire est « armée », l'élément attendu demande le focus dès qu'il apparaît.
 */
internal const val ROW = "row:"
internal const val REMOVE = "remove:"

internal class FocusMemory {
    var saved: String? = null
        private set
    var armed by mutableStateOf(true)
        private set

    /** L'élément choisi en dernier, tant qu'il est affiché : le menu de la télé y ramène. */
    var holder: FocusRequester? = null

    /** Les lignes affichées au dernier [follow], pour trouver la voisine d'une ligne retirée. */
    private var rows = emptyList<String>()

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

    /**
     * La liste affichée contient désormais [ids] (lignes « $ROW<id> » et « $REMOVE<id> »). Si la ligne
     * choisie a été retirée, sa voisine prend le focus ; si elle a changé de place, le focus la suit ;
     * si la liste s'est vidée, le bouton « Retour » le reprend.
     */
    fun follow(ids: List<String>) {
        val before = rows
        rows = ids
        if (ids.isEmpty()) {
            if (before.isNotEmpty()) reset()
            return
        }
        val key = saved ?: return
        val id = key.rowId() ?: return
        val was = before.indexOf(id)
        if (was < 0) return
        val now = ids.indexOf(id)
        if (now < 0) {
            moveTo(ROW + ids[was.coerceAtMost(ids.lastIndex)])
        } else if (now != was) {
            moveTo(key)
        }
    }

    /** La place, dans [ids], de la ligne qui attend le focus : elle doit être affichée pour le prendre. */
    fun awaitedRow(ids: List<String>): Int? {
        if (!armed) return null
        val id = saved?.rowId() ?: return null
        return ids.indexOf(id).takeIf { it >= 0 }
    }

    private fun String.rowId() =
        when {
            startsWith(ROW) -> removePrefix(ROW)
            startsWith(REMOVE) -> removePrefix(REMOVE)
            else -> null
        }

    /** Oublie le choix : l'élément par défaut reprend la main. */
    fun reset() {
        saved = null
        armed = true
    }
}
