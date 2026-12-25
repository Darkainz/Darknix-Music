package org.darknix.music.lecteur

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import org.darknix.music.source.MusicSource
import kotlin.time.Duration

fun track(id: String) = Track(id, id, emptyList())

class FakeEngine : AudioEngine {
    override val state = MutableStateFlow(EngineState())
    val loads = mutableListOf<String>()
    val seeks = mutableListOf<Duration>()
    override val pauseRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    var onStop: () -> Unit = {}

    /** Si vrai, chaque chargement échoue avant même le retour de [load]. */
    var failImmediately = false

    override fun load(
        track: Track,
        stream: StreamInfo,
    ) {
        loads += track.id
        state.value =
            EngineState(track.id, if (failImmediately) PlaybackStatus.FAILED else PlaybackStatus.LOADING)
    }

    override fun pause() {
        state.value = state.value.copy(status = PlaybackStatus.PAUSED)
    }

    override fun resume() {
        state.value = state.value.copy(status = PlaybackStatus.PLAYING)
    }

    override fun seekTo(position: Duration) {
        seeks += position
    }

    override fun stop() {
        onStop()
        state.value = EngineState()
    }

    fun emit(
        status: PlaybackStatus,
        trackId: String? = state.value.trackId,
        position: Duration = Duration.ZERO,
        error: MusicError? = null,
    ) {
        state.value = EngineState(trackId, status, position, error = error)
    }
}

class FakeSource : MusicSource {
    val requests = mutableListOf<String>()
    val completed = mutableListOf<String>()
    val relatedRequests = mutableListOf<String>()
    var latency = Duration.ZERO
    var related = emptyMap<String, List<Track>>()

    /** Échecs à renvoyer, dans l'ordre, pour chaque titre ; ensuite le flux réussit. */
    val failures = mutableMapOf<String, ArrayDeque<MusicError>>()

    fun fail(
        id: String,
        error: MusicError,
        times: Int = 100,
    ) {
        failures[id] = ArrayDeque(List(times) { error })
    }

    override suspend fun stream(track: Track): Outcome<StreamInfo> {
        val trackId = track.id
        requests += trackId
        delay(latency)
        completed += trackId
        val error = failures[trackId]?.removeFirstOrNull()
        return if (error == null) Outcome.Success(StreamInfo("url", "audio/test")) else Outcome.Failure(error)
    }

    override suspend fun related(trackId: String): Outcome<List<Track>> {
        relatedRequests += trackId
        delay(latency)
        return Outcome.Success(related[trackId].orEmpty())
    }

    override suspend fun search(query: String): Outcome<SearchResults> = unused()

    override suspend fun searchMore(continuation: String): Outcome<SearchResults> = unused()

    override suspend fun artwork(url: String): Outcome<ByteArray> = unused()

    override suspend fun album(id: String): Outcome<AlbumPage> = unused()

    override suspend fun artist(id: String): Outcome<ArtistPage> = unused()

    override suspend fun playlist(id: String): Outcome<PlaylistPage> = unused()

    private fun unused(): Nothing = error("non utilisé")
}
