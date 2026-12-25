package org.darknix.music.domaine

/** File d'attente. [currentIndex] vaut null quand aucun titre n'est choisi. */
data class PlayQueue(
    val tracks: List<Track> = emptyList(),
    val currentIndex: Int? = null,
)
