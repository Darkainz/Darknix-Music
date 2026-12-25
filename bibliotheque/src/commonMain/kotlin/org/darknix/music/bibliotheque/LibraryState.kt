package org.darknix.music.bibliotheque

/** La bibliothèque vue par l'application : elle s'ouvre en arrière-plan et peut rester inaccessible. */
sealed interface LibraryState {
    data object Opening : LibraryState

    data class Ready(
        val library: Library,
    ) : LibraryState

    /** [newer] : la base vient d'une version plus récente de l'application ; elle n'est pas touchée. */
    data class Unavailable(
        val newer: Boolean,
    ) : LibraryState
}
