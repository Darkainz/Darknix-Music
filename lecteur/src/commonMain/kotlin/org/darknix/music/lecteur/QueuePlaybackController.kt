package org.darknix.music.lecteur

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PlayQueue
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import org.darknix.music.source.MusicSource
import kotlin.coroutines.ContinuationInterceptor
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Contrôleur commun aux plateformes.
 *
 * Tout l'état est confiné au dispatcher de [parentScope], limité à un fil : les commandes peuvent
 * venir de n'importe où, et [engine] est toujours appelé depuis ce dispatcher (Dispatchers.Main sur Android).
 *
 * Un échec est retenté. Sans réseau, la lecture s'arrête sur le titre et [resume] réessaie.
 * Sans moteur audio, elle s'arrête tout de suite.
 * Les autres titres en échec sont sautés, et trois de suite arrêtent la lecture.
 */
class QueuePlaybackController(
    private val engine: AudioEngine,
    private val source: MusicSource,
    parentScope: CoroutineScope,
    private val diagnostics: Diagnostics = Diagnostics.NONE,
) : PlaybackController {
    private val scope: CoroutineScope

    init {
        val context = parentScope.coroutineContext
        val dispatcher = context[ContinuationInterceptor] as? CoroutineDispatcher ?: Dispatchers.Default
        scope = CoroutineScope(context + SupervisorJob(context[Job]) + dispatcher.limitedParallelism(1))
    }

    private val mutableState = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    private val queue: PlayQueue get() = mutableState.value.queue

    /** Titre confié au moteur. Les évènements d'un autre titre, ou reçus quand il est null, sont périmés. */
    private var loadedTrackId: String? = null
    private var playWhenReady = false

    /** Une pause survenue depuis le dernier « Suivant » en attente de la suite de la file. */
    private var pausedSinceNext = false
    private var pendingSeek: Duration? = null
    private var lastPosition = Duration.ZERO
    private var failurePosition = Duration.ZERO
    private var retries = 0

    /** Demande de flux en cours, puis chargement par le moteur : pour les durées du journal. */
    private var requestedAt = TimeSource.Monotonic.markNow()
    private var loadedAt = requestedAt
    private var playingLogged = false
    private var failedTracks = 0

    /** Parmi eux, ceux que la source a refusés. */
    private var refusedTracks = 0

    /** Obtention du flux, ou attente de la suite de la file. */
    private var loadJob: Job? = null
    private var nextJob: Job? = null
    private var extendJob: Job? = null

    init {
        scope.launch { engine.state.collect(::onEngineState) }
        scope.launch { engine.pauseRequests.collect { pauseNow() } }
    }

    override fun playAll(
        tracks: List<Track>,
        startIndex: Int,
    ) = command {
        if (tracks.isEmpty()) {
            halt()
            mutableState.value = PlaybackState()
        } else {
            // Pas de halt() : le moteur ne s'arrête que dans playCurrent, une fois l'état passé à LOADING.
            cancelJobs()
            userJump(PlayQueue(tracks, startIndex.coerceIn(tracks.indices)))
        }
    }

    override fun next() =
        command {
            val target = queue.next()
            if (target != null) {
                userJump(target)
            } else if (queue.current != null && nextJob?.isActive != true) {
                val from = queue.currentIndex
                // Rien ne change tant que la suite n'est pas là : il n'y en a peut-être aucune.
                pausedSinceNext = false
                nextJob =
                    scope.launch {
                        extendIfNeeded()?.join()
                        // La fin naturelle du titre a pu avancer entre-temps.
                        if (queue.currentIndex == from) {
                            queue.next()?.let {
                                // L'intention de jouer date de l'appui : une pause faite pendant l'attente reste.
                                playWhenReady = !pausedSinceNext
                                resetFailures()
                                jump(it)
                            }
                        }
                    }
            }
        }

    override fun previous() =
        command {
            if (queue.current != null) userJump(queue.previous() ?: queue)
        }

    override fun pause() = command(::pauseNow)

    private fun pauseNow() {
        playWhenReady = false
        pausedSinceNext = true
        if (loadedTrackId != null) {
            engine.pause()
        } else if (loadJob?.isActive == true) {
            mutableState.update { it.copy(status = PlaybackStatus.PAUSED) }
        }
    }

    override fun resume() =
        command {
            playWhenReady = true
            pausedSinceNext = false
            val status = mutableState.value.status
            when {
                loadedTrackId != null -> engine.resume()
                loadJob?.isActive == true -> mutableState.update { it.copy(status = PlaybackStatus.LOADING) }
                queue.current != null -> {
                    resetFailures()
                    playCurrent(startAt = if (status == PlaybackStatus.FAILED) lastPosition else Duration.ZERO)
                }
            }
        }

    override fun seekTo(position: Duration) =
        command {
            if (loadedTrackId != null) {
                engine.seekTo(position)
            } else if (loadJob?.isActive == true) {
                pendingSeek = position
            }
        }

    override fun stop() =
        command {
            halt()
            mutableState.update {
                it.copy(status = PlaybackStatus.IDLE, position = Duration.ZERO, error = null)
            }
        }

    /** Arrête le moteur et abandonne le contrôleur. */
    fun close() {
        scope.launch {
            halt()
            scope.cancel()
        }
    }

    private fun command(block: () -> Unit) {
        scope.launch { block() }
    }

    private fun cancelJobs() {
        loadJob?.cancel()
        nextJob?.cancel()
        extendJob?.cancel()
    }

    private fun halt() {
        cancelJobs()
        loadedTrackId = null
        engine.stop()
    }

    private fun resetFailures() {
        retries = 0
        failedTracks = 0
        refusedTracks = 0
        failurePosition = Duration.ZERO
        mutableState.update { it.copy(error = null) }
    }

    private fun userJump(target: PlayQueue) {
        playWhenReady = true
        resetFailures()
        jump(target)
    }

    private fun jump(target: PlayQueue) {
        nextJob?.cancel()
        retries = 0
        lastPosition = Duration.ZERO
        failurePosition = Duration.ZERO
        mutableState.update { it.copy(queue = target) }
        playCurrent()
    }

    private fun playCurrent(
        startAt: Duration = Duration.ZERO,
        after: Duration = Duration.ZERO,
    ) {
        val track = queue.current ?: return
        loadJob?.cancel()
        loadedTrackId = null
        pendingSeek = startAt.takeIf { it > Duration.ZERO }
        // L'état d'abord : la session média le lit pendant que le moteur s'arrête.
        mutableState.update {
            it.copy(
                status = if (playWhenReady) PlaybackStatus.LOADING else PlaybackStatus.PAUSED,
                position = startAt,
                duration = track.duration,
            )
        }
        engine.stop()
        loadJob =
            scope.launch {
                delay(after)
                requestedAt = TimeSource.Monotonic.markNow()
                diagnostics.log(DiagnosticStep.REQUEST, track.id, reason = "start")
                val result = safely { source.stream(track) }
                diagnostics.log(
                    DiagnosticStep.RESULT,
                    track.id,
                    reason = if (result is Outcome.Failure) result.error.name else "success",
                    elapsed = requestedAt.elapsedNow(),
                )
                when (result) {
                    is Outcome.Success -> load(track, result.value)
                    is Outcome.Failure -> onFailure(result.error, retryable = result.error.isTransient())
                }
            }
        extendIfNeeded()
    }

    private fun load(
        track: Track,
        stream: StreamInfo,
    ) {
        loadedTrackId = track.id
        loadedAt = TimeSource.Monotonic.markNow()
        playingLogged = false
        engine.load(track, stream)
        pendingSeek?.let(engine::seekTo)
        pendingSeek = null
        if (!playWhenReady) engine.pause()
        // Un échec immédiat peut redonner l'état déjà observé, que le flux ne réémettrait pas.
        onEngineState(engine.state.value)
    }

    private fun onEngineState(engineState: EngineState) {
        if (loadedTrackId == null || engineState.trackId != loadedTrackId) return
        when (engineState.status) {
            PlaybackStatus.IDLE -> return
            PlaybackStatus.LOADING -> Unit
            PlaybackStatus.PLAYING -> {
                if (!playingLogged) {
                    playingLogged = true
                    diagnostics.log(
                        DiagnosticStep.ENGINE,
                        loadedTrackId,
                        reason = "playing",
                        elapsed = loadedAt.elapsedNow(),
                    )
                }
                playWhenReady = true
                failedTracks = 0
                refusedTracks = 0
                // Une longue lecture réussie redonne droit aux réessais (URL expirée, coupure).
                if (engineState.position > failurePosition + PROGRESS_RESTORING_RETRIES) retries = 0
            }
            PlaybackStatus.PAUSED -> {
                // Seule une vraie transition compte : un titre déjà en pause peut répéter son état.
                if (playWhenReady) pausedSinceNext = true
                playWhenReady = false
            }
            PlaybackStatus.ENDED -> {
                loadedTrackId = null
                failedTracks = 0
                refusedTracks = 0
                advance(PlaybackStatus.ENDED)
                return
            }
            PlaybackStatus.FAILED -> {
                // Même un refus peut venir d'une URL périmée : on redemande un flux.
                val error = engineState.error ?: MusicError.SOURCE_FAILURE
                diagnostics.log(
                    DiagnosticStep.ENGINE,
                    loadedTrackId,
                    reason = engineState.errorDetail?.let { "${error.name}+$it" } ?: error.name,
                    http = engineState.httpStatus,
                    elapsed = loadedAt.elapsedNow(),
                )
                onFailure(error, retryable = error != MusicError.PLAYER_UNAVAILABLE)
                return
            }
        }
        if (engineState.position > Duration.ZERO) lastPosition = engineState.position
        mutableState.update {
            it.copy(
                status = engineState.status,
                position = engineState.position,
                duration = engineState.duration ?: it.duration,
            )
        }
    }

    private fun onFailure(
        error: MusicError,
        retryable: Boolean,
    ) {
        loadedTrackId = null
        failurePosition = lastPosition
        if (retryable && retries < MAX_RETRIES) {
            retries++
            diagnostics.log(
                DiagnosticStep.RETRY,
                queue.current?.id,
                reason = "${error.name}+attempt+$retries",
                elapsed = RETRY_DELAY * retries,
            )
            playCurrent(startAt = lastPosition, after = RETRY_DELAY * retries)
            return
        }
        // Ces pannes ne tiennent pas au titre : passer au suivant ne servirait à rien.
        val blocking = error == MusicError.NO_NETWORK || error == MusicError.PLAYER_UNAVAILABLE
        if (!blocking) failedTracks++
        if (error == MusicError.STREAM_REFUSED) refusedTracks++
        when {
            blocking -> fail(error)
            failedTracks >= MAX_FAILED_TRACKS -> {
                fail(
                    if (refusedTracks >= failedTracks) {
                        MusicError.TOO_MANY_UNAVAILABLE
                    } else {
                        MusicError.TOO_MANY_FAILURES
                    },
                )
            }
            else -> {
                diagnostics.log(DiagnosticStep.SKIP, queue.current?.id, reason = error.name)
                mutableState.update {
                    it.copy(status = if (playWhenReady) PlaybackStatus.LOADING else it.status, error = error)
                }
                engine.stop()
                advance(PlaybackStatus.FAILED)
            }
        }
    }

    private fun fail(error: MusicError) {
        diagnostics.log(DiagnosticStep.STOP, queue.current?.id, reason = error.name)
        mutableState.update { it.copy(status = PlaybackStatus.FAILED, error = error) }
        engine.stop()
    }

    /** Passe au titre suivant ; [otherwise] est l'état final s'il n'y en a aucun. */
    private fun advance(otherwise: PlaybackStatus) {
        val target = queue.next()
        if (target != null) {
            jump(target)
            return
        }
        mutableState.update {
            it.copy(status = if (playWhenReady) PlaybackStatus.LOADING else PlaybackStatus.PAUSED)
        }
        loadJob =
            scope.launch {
                extendIfNeeded()?.join()
                val extended = queue.next()
                if (extended != null) {
                    jump(extended)
                } else {
                    mutableState.update { it.copy(status = otherwise) }
                }
            }
    }

    /** Ajoute des titres proches quand il reste au plus un titre. Renvoie la tâche en cours, s'il y en a une. */
    private fun extendIfNeeded(): Job? {
        extendJob?.takeIf { it.isActive }?.let { return it }
        val index = queue.currentIndex ?: return null
        if (index < queue.tracks.lastIndex - 1) return null
        val seed = queue.tracks.last().id
        return scope
            .launch {
                val result = safely { source.related(seed) }
                if (result is Outcome.Success) {
                    val known = queue.tracks.mapTo(mutableSetOf()) { it.id }
                    val more = result.value.filter { known.add(it.id) }
                    mutableState.update { it.copy(queue = it.queue.append(more)) }
                }
            }.also { extendJob = it }
    }

    /** La source ne doit pas lever d'exception ; si elle le fait, son message (qui peut contenir l'URL) est perdu. */
    private suspend fun <T> safely(call: suspend () -> Outcome<T>): Outcome<T> {
        val result =
            try {
                call()
            } catch (_: CancellationException) {
                Outcome.Failure(MusicError.SOURCE_FAILURE)
            } catch (_: Exception) {
                Outcome.Failure(MusicError.SOURCE_FAILURE)
            }
        currentCoroutineContext().ensureActive()
        return result
    }

    private fun MusicError.isTransient() = this == MusicError.NO_NETWORK || this == MusicError.SOURCE_FAILURE

    private companion object {
        private const val MAX_RETRIES = 2
        private const val MAX_FAILED_TRACKS = 3
        private val RETRY_DELAY = 1.seconds
        private val PROGRESS_RESTORING_RETRIES = 30.seconds
    }
}
