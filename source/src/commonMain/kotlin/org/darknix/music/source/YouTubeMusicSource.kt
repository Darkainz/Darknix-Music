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
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.moreItems
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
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
 * YouTube, via innertubex. Les titres et la suite automatique viennent du YouTube classique ; les artistes
 * et les playlists de YouTube Music, indisponible dans certaines régions. Seuls les flux directs sont demandés (ni HLS ni SABR).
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
        background {
            val stream =
                extractor.extract(
                    videoId = trackId,
                    hints = ContentHints(wantVideo = false).withStreamCapabilities(allowHls = false, allowSabr = false),
                    audioQuality = quality.toLibrary(),
                )
            if (stream == null) Outcome.Failure(MusicError.STREAM_REFUSED) else Outcome.Success(stream.toStreamInfo())
        }

    override suspend fun search(query: String): Outcome<SearchResults> =
        background {
            if (query.isBlank()) return@background Outcome.Success(SearchResults())
            coroutineScope {
                // YouTube Music peut refuser la région : les titres restent utiles sans lui.
                val music = async { guarded { Outcome.Success(innerTube.searchPage(query).toSearchResults()) } }
                val videos = WebParser.search(webSearch(query = query))
                Outcome.Success(mergeSearch(videos.tracks, videos.continuation, music.await()))
            }
        }

    override suspend fun searchMore(continuation: String): Outcome<SearchResults> =
        background {
            val page = WebParser.search(webSearch(continuation = continuation))
            Outcome.Success(SearchResults(tracks = page.tracks, continuation = page.continuation))
        }

    override suspend fun related(trackId: String): Outcome<List<Track>> =
        background {
            val mix = WebParser.mix(webNext(trackId, "RD$trackId")).filter { it.id != trackId }
            val tracks = mix.ifEmpty { WebParser.related(webNext(trackId)).filter { it.id != trackId } }
            Outcome.Success(tracks)
        }

    override suspend fun artist(id: String): Outcome<ArtistPage> =
        background {
            val page = innerTube.artistPage(id)
            if (page == null) Outcome.Failure(MusicError.SOURCE_FAILURE) else Outcome.Success(page.toDomain())
        }

    override suspend fun playlist(id: String): Outcome<PlaylistPage> =
        background {
            val page = innerTube.playlistPage(id)
            if (page == null) {
                Outcome.Failure(MusicError.SOURCE_FAILURE)
            } else {
                val tracks =
                    collectTracks(page.items) { token ->
                        // Une page suivante en panne ne doit pas faire perdre les précédentes.
                        (guarded { Outcome.Success(innerTube.moreItems(token)) } as? Outcome.Success)?.value
                    }
                Outcome.Success(PlaylistPage(page.playlist.toDomain(), tracks))
            }
        }

    /** Pas d'albums à cette étape. */
    override suspend fun album(id: String): Outcome<AlbumPage> = Outcome.Failure(MusicError.NOT_IMPLEMENTED)

    override suspend fun artwork(url: String): Outcome<ByteArray> =
        background {
            if (!url.startsWith("https://")) return@background Outcome.Failure(MusicError.SOURCE_FAILURE)
            httpClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) return@execute Outcome.Failure(MusicError.SOURCE_FAILURE)
                val bytes = response.bodyAsChannel().readBuffer(MAX_ARTWORK_BYTES + 1L).readByteArray()
                if (bytes.size > MAX_ARTWORK_BYTES) {
                    Outcome.Failure(MusicError.SOURCE_FAILURE)
                } else {
                    Outcome.Success(bytes)
                }
            }
        }

    /** L'appelant est sur le fil de l'interface : les réponses, volumineuses, se lisent ailleurs. */
    private suspend fun <T> background(call: suspend () -> Outcome<T>): Outcome<T> =
        guardedOn(Dispatchers.Default, call)

    private suspend fun webSearch(
        query: String? = null,
        continuation: String? = null,
    ): JsonObject =
        innerTube
            .search(YouTubeClient.WEB, query = query, continuation = continuation, setLogin = false)
            .toJson()

    private suspend fun webNext(
        videoId: String,
        playlistId: String? = null,
    ): JsonObject = innerTube.next(YouTubeClient.WEB, videoId = videoId, playlistId = playlistId).toJson()

    private suspend fun HttpResponse.toJson(): JsonObject {
        if (!status.isSuccess()) throw IllegalStateException("réponse refusée")
        return Json.parseToJsonElement(bodyAsText()).jsonObject
    }

    override fun close() {
        innerTube.close()
        httpClient.close()
    }
}

private const val MAX_ARTWORK_BYTES = 4 * 1024 * 1024

internal suspend fun <T> guardedOn(
    dispatcher: CoroutineDispatcher,
    call: suspend () -> Outcome<T>,
): Outcome<T> = withContext(dispatcher) { guarded { call() } }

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
