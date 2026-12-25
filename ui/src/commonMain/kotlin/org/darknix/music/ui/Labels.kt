package org.darknix.music.ui

import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Track
import org.darknix.music.lecteur.PlaybackStatus
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.catalog_unavailable
import org.darknix.music.ui.resources.error_no_network
import org.darknix.music.ui.resources.error_not_implemented
import org.darknix.music.ui.resources.error_player_unavailable
import org.darknix.music.ui.resources.error_source_failure
import org.darknix.music.ui.resources.error_stream_refused
import org.darknix.music.ui.resources.error_too_many_failures
import org.darknix.music.ui.resources.error_too_many_unavailable
import org.darknix.music.ui.resources.status_ended
import org.darknix.music.ui.resources.status_failed
import org.darknix.music.ui.resources.status_idle
import org.darknix.music.ui.resources.status_loading
import org.darknix.music.ui.resources.status_paused
import org.darknix.music.ui.resources.status_playing
import kotlin.time.Duration

internal fun Duration.format(): String {
    val seconds = (inWholeSeconds % 60).toString().padStart(2, '0')
    if (inWholeHours == 0L) return "$inWholeMinutes:$seconds"
    return "$inWholeHours:${(inWholeMinutes % 60).toString().padStart(2, '0')}:$seconds"
}

internal fun Track.artistNames(): String = artists.joinToString { it.name }

internal fun PlaybackStatus.label() =
    when (this) {
        PlaybackStatus.IDLE -> Res.string.status_idle
        PlaybackStatus.LOADING -> Res.string.status_loading
        PlaybackStatus.PLAYING -> Res.string.status_playing
        PlaybackStatus.PAUSED -> Res.string.status_paused
        PlaybackStatus.ENDED -> Res.string.status_ended
        PlaybackStatus.FAILED -> Res.string.status_failed
    }

/** Panne des seuls artistes et playlists, quand la recherche de titres a répondu. */
internal fun MusicError.catalogLabel() =
    if (this == MusicError.NO_NETWORK) Res.string.error_no_network else Res.string.catalog_unavailable

internal fun MusicError.label() =
    when (this) {
        MusicError.NO_NETWORK -> Res.string.error_no_network
        MusicError.STREAM_REFUSED -> Res.string.error_stream_refused
        MusicError.SOURCE_FAILURE -> Res.string.error_source_failure
        MusicError.TOO_MANY_FAILURES -> Res.string.error_too_many_failures
        MusicError.TOO_MANY_UNAVAILABLE -> Res.string.error_too_many_unavailable
        MusicError.NOT_IMPLEMENTED -> Res.string.error_not_implemented
        MusicError.PLAYER_UNAVAILABLE -> Res.string.error_player_unavailable
    }
