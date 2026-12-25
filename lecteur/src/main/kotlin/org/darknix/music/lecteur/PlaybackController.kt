package org.darknix.music.lecteur

import kotlinx.coroutines.flow.StateFlow
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.PlayQueue
import org.darknix.music.domaine.Track
import kotlin.time.Duration

/** Commandes de lecture de la file d'attente, communes aux plateformes. */
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    fun playAll(
        tracks: List<Track>,
        startIndex: Int = 0,
    )

    fun next()

    fun previous()

    fun pause()

    fun resume()

    fun seekTo(position: Duration)

    fun stop()
}

data class PlaybackState(
    val queue: PlayQueue = PlayQueue(),
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val position: Duration = Duration.ZERO,
    val duration: Duration? = null,
    /** Dernier échec à signaler, même si la lecture continue avec le titre suivant. */
    val error: MusicError? = null,
)
