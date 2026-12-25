package org.darknix.music.lecteur

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Ce que la session média montre d'un titre ; Media3 télécharge lui-même la pochette. */
fun Track.toMediaMetadata(): MediaMetadata =
    MediaMetadata
        .Builder()
        .setTitle(title)
        .setArtist(artists.joinToString { it.name })
        .setArtworkUri(artworkUrl?.let(Uri::parse))
        .build()

/** Moteur Android et TV. Tout se passe sur le fil principal, celui de [scope] compris. */
@OptIn(UnstableApi::class)
class Media3AudioEngine(
    context: Context,
    scope: CoroutineScope,
    private val diagnostics: Diagnostics = Diagnostics.NONE,
) : AudioEngine {
    /** Pour la session média. Les commandes passent par le contrôleur, pas par ce lecteur. */
    val player: Player
        get() = exoPlayer

    private val exoPlayer =
        ExoPlayer
            .Builder(context)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            ).setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

    private val mutableState = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    private val mutablePauseRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val pauseRequests: Flow<Unit> = mutablePauseRequests.asSharedFlow()

    private var trackId: String? = null
    private var knownDuration: Duration? = null

    private val appContext = context.applicationContext

    // Casque débranché : ExoPlayer met bien en pause, mais n'en dit plus rien s'il l'était déjà pour
    // la même raison, par exemple quand aucun titre n'est chargé. Sans ce récepteur, le chargement
    // suivant jouerait sur le haut-parleur.
    private val noisyReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    mutablePauseRequests.tryEmit(Unit)
                }
            }
        }

    init {
        appContext.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        exoPlayer.addListener(
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) = publish()
            },
        )
        scope.launch {
            while (true) {
                delay(POSITION_PERIOD)
                if (exoPlayer.isPlaying) publish()
            }
        }
    }

    override fun load(
        track: Track,
        stream: StreamInfo,
    ) {
        trackId = null
        val item =
            MediaItem
                .Builder()
                .setMediaId(track.id)
                .setUri("darknix://track/${track.id}")
                .setMediaMetadata(track.toMediaMetadata())
                .build()
        val source =
            ProgressiveMediaSource
                .Factory { ChunkedDataSource { stream.openReader(diagnostics, track.id) } }
                .createMediaSource(item)
        exoPlayer.setMediaSource(source)
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
        knownDuration = track.duration
        trackId = track.id
        publish()
    }

    override fun pause() {
        exoPlayer.pause()
        publish()
    }

    override fun resume() {
        exoPlayer.play()
        publish()
    }

    override fun seekTo(position: Duration) {
        exoPlayer.seekTo(position.inWholeMilliseconds)
        publish()
    }

    override fun stop() {
        trackId = null
        // L'élément reste dans le lecteur : la session garde un titre à montrer entre deux flux.
        exoPlayer.stop()
        publish()
    }

    fun release() {
        trackId = null
        appContext.unregisterReceiver(noisyReceiver)
        exoPlayer.release()
    }

    private fun publish() {
        val id = trackId
        if (id == null) {
            mutableState.value = EngineState()
            return
        }
        val error = exoPlayer.playerError
        val duration = exoPlayer.duration
        mutableState.value =
            EngineState(
                trackId = id,
                status = status(error),
                position = exoPlayer.currentPosition.milliseconds,
                duration = if (duration == C.TIME_UNSET) knownDuration else duration.milliseconds,
                error = error?.toMusicError(),
                // Constante de Media3 (« ERROR_CODE_... »), jamais le message.
                errorDetail = error?.errorCodeName,
                httpStatus = error?.readFailure()?.httpStatus,
            )
    }

    private fun status(error: PlaybackException?): PlaybackStatus {
        // Une perte passagère du son (appel, autre application) est une vraie pause.
        val wantsPlay =
            exoPlayer.playWhenReady &&
                exoPlayer.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        return when {
            error != null -> PlaybackStatus.FAILED
            exoPlayer.playbackState == Player.STATE_ENDED -> PlaybackStatus.ENDED
            !wantsPlay -> PlaybackStatus.PAUSED
            exoPlayer.playbackState == Player.STATE_READY -> PlaybackStatus.PLAYING
            else -> PlaybackStatus.LOADING
        }
    }

    private fun PlaybackException.toMusicError(): MusicError = readFailure()?.error ?: MusicError.SOURCE_FAILURE

    private fun PlaybackException.readFailure(): StreamReadException? =
        generateSequence<Throwable>(this) { it.cause }
            .take(MAX_CAUSES)
            .filterIsInstance<StreamReadException>()
            .firstOrNull()

    private companion object {
        private val POSITION_PERIOD = 500.milliseconds
        private const val MAX_CAUSES = 10
    }
}
