package org.darknix.music

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import org.darknix.music.bibliotheque.LibraryState
import org.darknix.music.bibliotheque.openLibrary
import org.darknix.music.bibliotheque.openingLibrary

/**
 * La seule instance de la bibliothèque du processus : ses listes ne suivent que ses propres écritures. Elle
 * survit au service, qu'Android peut arrêter puis recréer. À n'appeler que sur le fil principal.
 */
internal object ProcessLibrary {
    private val scope = CoroutineScope(SupervisorJob())
    private var state: StateFlow<LibraryState>? = null

    fun get(context: Context): StateFlow<LibraryState> {
        state?.let { return it }
        val application = context.applicationContext
        return scope.openingLibrary { openLibrary(application) }.also { state = it }
    }
}
