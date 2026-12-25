package org.darknix.music.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.darknix.music.bibliotheque.LibraryState
import org.darknix.music.domaine.Track
import org.darknix.music.lecteur.PlaybackState
import org.darknix.music.lecteur.PlaybackStatus

/**
 * Enregistre dans les récents chaque titre qui atteint l'état « en lecture » : un titre en échec n'y entre
 * pas. À lancer par le propriétaire du lecteur (service Android, application Windows), sur le fil du
 * contrôleur, pour que les écoutes écran éteint comptent.
 */
suspend fun recordHistory(
    playback: Flow<PlaybackState>,
    library: Flow<LibraryState>,
) {
    startedTracks(playback).collect { track ->
        val ready = library.first { it != LibraryState.Opening } as? LibraryState.Ready ?: return@collect
        try {
            ready.library.addToHistory(track)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Une écoute non enregistrée ne doit pas arrêter la lecture ni les suivantes.
        }
    }
}

/** Une fois par écoute : une pause puis une reprise ne comptent pas à nouveau. */
private fun startedTracks(playback: Flow<PlaybackState>): Flow<Track> =
    flow {
        var counted: Pair<Int?, String>? = null
        playback.collect { state ->
            val track = state.queue.current
            when (state.status) {
                PlaybackStatus.PLAYING -> {
                    val listening = track?.let { state.queue.currentIndex to it.id }
                    if (listening != null && listening != counted) {
                        counted = listening
                        emit(track)
                    }
                }

                PlaybackStatus.PAUSED -> Unit
                PlaybackStatus.IDLE, PlaybackStatus.LOADING, PlaybackStatus.ENDED, PlaybackStatus.FAILED ->
                    counted = null
            }
        }
    }
