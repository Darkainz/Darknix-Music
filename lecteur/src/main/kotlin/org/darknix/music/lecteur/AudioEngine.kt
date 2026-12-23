package org.darknix.music.lecteur

import kotlinx.coroutines.flow.StateFlow
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import kotlin.time.Duration

/** Moteur audio d'une plateforme : il joue un seul titre à la fois. */
interface AudioEngine {
    val state: StateFlow<EngineState>

    fun load(
        track: Track,
        stream: StreamInfo,
    )

    fun pause()

    fun resume()

    fun seekTo(position: Duration)

    fun stop()
}

data class EngineState(
    val trackId: String? = null,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val position: Duration = Duration.ZERO,
    val duration: Duration? = null,
    val error: MusicError? = null,
)

enum class PlaybackStatus {
    IDLE,
    LOADING,
    PLAYING,
    PAUSED,
    ENDED,
    FAILED,
}
