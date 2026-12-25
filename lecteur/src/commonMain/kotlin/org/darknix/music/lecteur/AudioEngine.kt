package org.darknix.music.lecteur

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import kotlin.time.Duration

/**
 * Moteur audio d'une plateforme : il joue un seul titre à la fois.
 *
 * Contrat attendu par le contrôleur :
 * - toutes les méthodes sont appelées depuis le dispatcher de sa portée, l'une après l'autre ;
 * - [load] lance la lecture, et [state] porte déjà l'identifiant du titre demandé à son retour ;
 * - [seekTo] et [pause] appelés juste après [load] sont respectés ;
 * - [PlaybackStatus.PAUSED] signale une vraie pause (commande ou système), pas une mise en tampon ;
 * - le flux se télécharge par plages bornées de [StreamInfo.chunkSizeBytes], avec [StreamInfo.headers] ;
 * - aucune erreur ni aucun journal ne contient l'URL.
 */
interface AudioEngine {
    val state: StateFlow<EngineState>

    /** Pauses demandées par le système (casque débranché), même quand aucun titre n'est chargé. */
    val pauseRequests: Flow<Unit>
        get() = emptyFlow()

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
    /** Pour le journal seulement : nom de code de la panne (jamais un message) et statut HTTP du flux. */
    val errorDetail: String? = null,
    val httpStatus: Int? = null,
)

enum class PlaybackStatus {
    IDLE,
    LOADING,
    PLAYING,
    PAUSED,
    ENDED,
    FAILED,
}
