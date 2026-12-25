package org.darknix.music.bibliotheque

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Ouvre la bibliothèque hors du fil de l'interface. [open] renvoie null si la base est trop récente. */
fun CoroutineScope.openingLibrary(open: () -> Library?): StateFlow<LibraryState> {
    val state = MutableStateFlow<LibraryState>(LibraryState.Opening)
    launch(Dispatchers.IO) {
        state.value =
            try {
                open()?.let { LibraryState.Ready(it) } ?: LibraryState.Unavailable(newer = true)
            } catch (_: Exception) {
                // Le message n'est pas repris : il peut contenir un chemin personnel.
                LibraryState.Unavailable(newer = false)
            } catch (_: LinkageError) {
                LibraryState.Unavailable(newer = false)
            }
    }
    return state.asStateFlow()
}
