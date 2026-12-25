package org.darknix.music.lecteur

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.media.callback.DefaultCallbackMedia
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Moteur Windows : libVLC (VLC doit être installé).
 *
 * libVLC ne reçoit jamais l'URL : elle lit les octets par [ChunkedReader]. Les appels à libVLC passent
 * par un fil à part, pour que l'interface ne se fige pas pendant une attente du réseau.
 */
class VlcAudioEngine(
    private vararg val extraOptions: String,
    private val diagnostics: Diagnostics = Diagnostics.NONE,
) : AudioEngine,
    AutoCloseable {
    private val mutableState = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    private val vlc = Executors.newSingleThreadExecutor { Thread(it, "libvlc").apply { isDaemon = true } }

    /** Utilisés seulement sur le fil [vlc]. */
    private var factory: MediaPlayerFactory? = null
    private var playback: Playback? = null

    /** Protégés par [lock], avec les écritures de l'état. */
    private val lock = Any()
    private var session: Session? = null

    private class Session(
        val trackId: String,
        val reader: ChunkedReader,
        var duration: Duration?,
    ) {
        var wantPlay = true
        var started = false
        var position = Duration.ZERO
        var pendingSeek: Duration? = null
        var ended = false
        var error: MusicError? = null

        fun toState() =
            EngineState(
                trackId = trackId,
                status =
                    when {
                        error != null -> PlaybackStatus.FAILED
                        ended -> PlaybackStatus.ENDED
                        !wantPlay -> PlaybackStatus.PAUSED
                        started -> PlaybackStatus.PLAYING
                        else -> PlaybackStatus.LOADING
                    },
                position = position,
                duration = duration,
                error = error,
                httpStatus = if (error != null) reader.failureStatus else null,
            )
    }

    private class Playback(
        val player: MediaPlayer,
        /** Gardé ici : libVLC rappelle ces fonctions tant que le lecteur vit. */
        val media: StreamMedia,
    )

    override fun load(
        track: Track,
        stream: StreamInfo,
    ) {
        val next = Session(track.id, stream.openReader(diagnostics, track.id), track.duration)
        replace(next)
        vlc.execute { start(next) }
    }

    override fun pause() = setPlaying(false)

    override fun resume() = setPlaying(true)

    override fun seekTo(position: Duration) {
        val current =
            update {
                if (it.started) {
                    it.position = position
                } else {
                    it.pendingSeek = position
                    it.position = position
                }
            } ?: return
        vlc.execute {
            if (isCurrent(current) && synchronized(lock) { current.started }) {
                playback?.player?.controls()?.setTime(position.inWholeMilliseconds)
            }
        }
    }

    override fun stop() {
        replace(null)
        vlc.execute { releasePlayer() }
    }

    override fun close() {
        replace(null)
        vlc.execute {
            releasePlayer()
            factory?.release()
            factory = null
        }
        vlc.shutdown()
        vlc.awaitTermination(CLOSE_TIMEOUT_S, TimeUnit.SECONDS)
    }

    private fun setPlaying(play: Boolean) {
        val current = update { it.wantPlay = play } ?: return
        vlc.execute {
            // Avant le début, libVLC ignore la pause : l'évènement « playing » l'applique.
            if (isCurrent(current) && synchronized(lock) { current.started }) {
                playback?.player?.controls()?.setPause(!synchronized(lock) { current.wantPlay })
            }
        }
    }

    private fun replace(next: Session?) {
        val previous =
            synchronized(lock) {
                session.also {
                    session = next
                    mutableState.value = next?.toState() ?: EngineState()
                }
            }
        // Débloque une lecture réseau en cours avant que libVLC n'attende son arrêt. Sans attente ici.
        previous?.reader?.close()
    }

    private fun isCurrent(candidate: Session) = synchronized(lock) { session === candidate }

    private fun update(change: (Session) -> Unit): Session? =
        synchronized(lock) {
            session?.also {
                change(it)
                mutableState.value = it.toState()
            }
        }

    private fun update(
        target: Session,
        change: Session.() -> Unit,
    ) = synchronized(lock) {
        if (session === target) {
            target.change()
            mutableState.value = target.toState()
        }
    }

    private fun start(target: Session) {
        if (!isCurrent(target)) return
        releasePlayer()
        try {
            val library = factory ?: MediaPlayerFactory("--no-video", "--quiet", *extraOptions).also { factory = it }
            val player = library.mediaPlayers().newMediaPlayer()
            val media = StreamMedia(target.reader)
            playback = Playback(player, media)
            player.events().addMediaPlayerEventListener(events(target))
            if (!player.media().play(media)) update(target) { error = MusicError.SOURCE_FAILURE }
        } catch (_: LinkageError) {
            update(target) { error = MusicError.PLAYER_UNAVAILABLE }
        } catch (_: RuntimeException) {
            // VLC absent : vlcj le signale ainsi quand la recherche de libVLC échoue.
            val missing = factory == null
            update(target) { error = if (missing) MusicError.PLAYER_UNAVAILABLE else MusicError.SOURCE_FAILURE }
        }
    }

    private fun releasePlayer() {
        playback?.player?.let {
            it.controls().stop()
            it.release()
        }
        playback = null
    }

    /** Évènements reçus sur un fil de libVLC : ils ne rappellent le lecteur que par [vlc]. */
    private fun events(target: Session) =
        object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) {
                var seek: Duration? = null
                var pause = false
                update(target) {
                    started = true
                    seek = pendingSeek
                    pendingSeek = null
                    pause = !wantPlay
                }
                if (seek == null && !pause) return
                vlc.execute {
                    if (!isCurrent(target)) return@execute
                    seek?.let { mediaPlayer.controls().setTime(it.inWholeMilliseconds) }
                    if (pause) mediaPlayer.controls().setPause(true)
                }
            }

            override fun timeChanged(
                mediaPlayer: MediaPlayer,
                newTime: Long,
            ) = update(target) { if (pendingSeek == null) position = newTime.milliseconds }

            override fun lengthChanged(
                mediaPlayer: MediaPlayer,
                newLength: Long,
            ) = update(target) { if (newLength > 0) duration = newLength.milliseconds }

            // Pour libVLC, un flux coupé ressemble à une fin normale : on regarde le lecteur d'octets.
            override fun finished(mediaPlayer: MediaPlayer) =
                update(target) {
                    val failure = reader.failure
                    if (failure != null) error = failure else ended = true
                }

            override fun error(mediaPlayer: MediaPlayer) =
                update(target) { error = reader.failure ?: MusicError.SOURCE_FAILURE }
        }

    /** Les octets du flux, tels que libVLC les demande. */
    private class StreamMedia(
        private val reader: ChunkedReader,
    ) : DefaultCallbackMedia(true) {
        override fun onGetSize(): Long = reader.length ?: UNKNOWN_SIZE

        override fun onOpen(): Boolean = reader.seek(0)

        override fun onRead(
            buffer: ByteArray,
            bufferSize: Int,
        ): Int = reader.read(buffer, 0, bufferSize)

        override fun onSeek(offset: Long): Boolean = reader.seek(offset)

        override fun onClose() = reader.release()
    }

    private companion object {
        /** UINT64_MAX pour libVLC. */
        private const val UNKNOWN_SIZE = -1L
        private const val CLOSE_TIMEOUT_S = 3L
    }
}
