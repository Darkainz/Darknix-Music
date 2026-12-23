package org.darknix.music.source

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track

enum class StreamQuality {
    HIGH,
    LOW,
}

/**
 * YouTube Music, via innertubex. Seuls les flux directs sont demandés (ni HLS ni SABR).
 * Les exceptions de la bibliothèque ne sortent pas d'ici : leurs messages peuvent contenir l'URL signée.
 */
class YouTubeMusicSource(
    private val quality: StreamQuality = StreamQuality.HIGH,
) : MusicSource,
    AutoCloseable {
    private val httpClient = HttpClient(OkHttp)
    private val innerTube = InnerTube(httpClient = httpClient)
    private val extractor: InnerTubeExtractor

    init {
        val configStore =
            RemotePlayerConfigStore(
                httpClient = httpClient,
                repository = PlayerConfigRepository.disabled(),
            )
        val cipher = YouTubeCipherService(httpClient, configStore)
        extractor =
            InnerTubeExtractor(
                configParser = YtConfigParserImpl(httpClient, innerTube, configStore, cipherService = cipher),
                cipherService = cipher,
                innerTube = innerTube,
            )
    }

    override suspend fun stream(trackId: String): Outcome<StreamInfo> =
        guarded {
            val stream =
                extractor.extract(
                    videoId = trackId,
                    hints = ContentHints(wantVideo = false).withStreamCapabilities(allowHls = false, allowSabr = false),
                    audioQuality = quality.toLibrary(),
                )
            if (stream == null) Outcome.Failure(MusicError.STREAM_REFUSED) else Outcome.Success(stream.toStreamInfo())
        }

    /** Pas encore : sans compte, la radio de YouTube Music ne renvoie que le titre de départ. */
    override suspend fun related(trackId: String): Outcome<List<Track>> = notYet()

    override suspend fun search(query: String): Outcome<SearchResults> = notYet()

    override suspend fun album(id: String): Outcome<AlbumPage> = notYet()

    override suspend fun artist(id: String): Outcome<ArtistPage> = notYet()

    override suspend fun playlist(id: String): Outcome<PlaylistPage> = notYet()

    override fun close() {
        innerTube.close()
        httpClient.close()
    }

    private fun notYet() = Outcome.Failure(MusicError.NOT_IMPLEMENTED)
}

private inline fun <T> guarded(call: () -> Outcome<T>): Outcome<T> =
    try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failure(e.toMusicError())
    }

internal fun Throwable.toMusicError(): MusicError =
    when (if (this is StreamResolveException) reason else null) {
        StreamResolveException.Reason.UNAVAILABLE,
        StreamResolveException.Reason.AGE_RESTRICTED,
        StreamResolveException.Reason.EXPLICIT_UNSUPPORTED,
        StreamResolveException.Reason.NO_MUSIC_VIDEO,
        -> MusicError.STREAM_REFUSED
        // Le reste peut être passager : panne de réseau, ou réponse inattendue.
        else ->
            if (generateSequence(this) { it.cause }.take(MAX_CAUSES).any { it is IOException }) {
                MusicError.NO_NETWORK
            } else {
                MusicError.SOURCE_FAILURE
            }
    }

private const val MAX_CAUSES = 10

internal fun StreamQuality.toLibrary(): AudioQuality =
    when (this) {
        StreamQuality.HIGH -> AudioQuality.HIGH
        StreamQuality.LOW -> AudioQuality.LOW
    }

internal fun ExtractedStream.toStreamInfo(): StreamInfo =
    StreamInfo(
        url = audioUrl,
        mimeType = mimeType.orEmpty(),
        headers = headers,
        contentLength = contentLengthBytes?.takeIf { it > 0 },
        chunkSizeBytes = rangeChunkSizeBytes.takeIf { it > 0 } ?: StreamInfo.DEFAULT_CHUNK_SIZE_BYTES,
    )
