package org.darknix.music.domaine

/** File d'attente. [currentIndex] vaut null quand aucun titre n'est choisi. */
data class PlayQueue(
    val tracks: List<Track> = emptyList(),
    val currentIndex: Int? = null,
) {
    val current: Track? get() = currentIndex?.let(tracks::getOrNull)

    /** La file placée sur [index], ou null s'il n'y a pas de titre à cet endroit. */
    fun jumpTo(index: Int): PlayQueue? = if (index in tracks.indices) copy(currentIndex = index) else null

    /** Null en fin de file. Sans titre choisi, va au premier. */
    fun next(): PlayQueue? = jumpTo(currentIndex?.plus(1) ?: 0)

    /** Null au début de la file ou sans titre choisi. */
    fun previous(): PlayQueue? = currentIndex?.let { jumpTo(it - 1) }

    fun append(more: List<Track>): PlayQueue = copy(tracks = tracks + more)
}
