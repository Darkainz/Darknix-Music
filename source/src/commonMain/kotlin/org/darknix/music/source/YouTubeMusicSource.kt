package org.darknix.music.source

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogger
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
import com.metrolist.innertubex.models.YouTubeLocale
import com.metrolist.innertubex.pages.ItemsPage
import com.metrolist.innertubex.pages.PageContinuation
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.YTItem
import com.metrolist.innertubex.pages.albumPage
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.moreItems
import com.metrolist.innertubex.pages.moreSearchResults
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import com.metrolist.innertubex.pages.watchQueue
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import org.darknix.music.domaine.diagnosticType
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

enum class StreamQuality {
    HIGH,
    LOW,
}

/**
 * YouTube, via innertubex. YouTube Music est la source principale ; il est indisponible ou restreint dans
 * certaines régions, où les titres et la suite automatique viennent alors du YouTube classique. Les albums,
 * artistes et playlists n'existent que sur YouTube Music. Seuls les flux directs sont demandés (ni HLS ni SABR).
 * Les exceptions de la bibliothèque ne sortent pas d'ici : leurs messages peuvent contenir l'URL signée.
 */
class YouTubeMusicSource internal constructor(
    /** Relue à chaque chargement : un changement de réglage vaut à partir du titre suivant. */
    private val quality: () -> StreamQuality,
    private val diagnostics: Diagnostics,
    systemLocale: Locale,
    /** Réservé aux tests : répond à la place du réseau. */
    interceptor: Interceptor?,
) : MusicSource,
    AutoCloseable {
    /**
     * [systemLocale] est la langue et la région envoyées à YouTube : celles de l'appareil, et non la langue
     * choisie pour l'interface, qui remplace la locale par défaut du processus.
     */
    constructor(
        systemLocale: Locale,
        quality: () -> StreamQuality = { StreamQuality.HIGH },
        diagnostics: Diagnostics = Diagnostics.NONE,
    ) : this(quality, diagnostics, systemLocale, null)

    private val httpClient = httpClient(interceptor)

    /** L'extraction des flux a son propre client, sans reprise des connexions inactives. */
    private val extractionClient = extractionHttpClient(interceptor)
    private val libraryDiagnostics = LibraryDiagnostics(diagnostics)
    private val libraryLogger = if (diagnostics.isEnabled) libraryDiagnostics else InnerTubeLogger.NONE
    private val innerTube =
        InnerTube(httpClient = httpClient, logger = libraryLogger).also {
            // Sinon la bibliothèque prend la locale par défaut du moment.
            it.locale = YouTubeLocale(gl = systemLocale.country, hl = systemLocale.toLanguageTag())
        }
    private val extractionTube =
        InnerTube(httpClient = extractionClient, logger = libraryLogger).also { it.locale = innerTube.locale }
    private val configStore =
        RemotePlayerConfigStore(
            httpClient = extractionClient,
            repository = PlayerConfigRepository.disabled(),
            logger = libraryLogger,
        )
    private val cipher = YouTubeCipherService(extractionClient, configStore, logger = libraryLogger)

    /** Remplacé quand YouTube rejette une demande : voir [extract]. */
    private val extractor = MutableStateFlow(newExtractor())

    private fun newExtractor() =
        InnerTubeExtractor(
            configParser =
                YtConfigParserImpl(
                    extractionClient,
                    extractionTube,
                    configStore,
                    cipherService = cipher,
                    logger = libraryLogger,
                ),
            cipherService = cipher,
            innerTube = extractionTube,
            logger = libraryLogger,
        )

    override suspend fun stream(track: Track): Outcome<StreamInfo> =
        background {
            streamWithFallback(
                track,
                extract = { id -> guarded { extract(id) } },
                search = { query ->
                    guarded {
                        try {
                            Outcome.Success(WebParser.search(webSearch(query = query)).tracks)
                        } catch (e: Exception) {
                            // Ni la recherche ni le message ne sont journalisés.
                            diagnostics.log(DiagnosticStep.SEARCH, track.id, reason = e.diagnosticType())
                            throw e
                        }
                    }
                },
                diagnostics = diagnostics,
            )
        }

    private suspend fun extract(videoId: String): Outcome<StreamInfo> {
        val start = TimeSource.Monotonic.markNow()
        diagnostics.log(DiagnosticStep.EXTRACTION, videoId, reason = "start")
        val current = extractor.value
        val stream =
            try {
                libraryDiagnostics.tracking(videoId) {
                    current.extract(
                        videoId = videoId,
                        hints =
                            ContentHints(wantVideo = false, playbackClientOverrideId = STREAM_CLIENT)
                                .withStreamCapabilities(allowHls = false, allowSabr = false),
                        audioQuality = quality().toLibrary(),
                    )
                }
            } catch (e: CancellationException) {
                diagnostics.log(DiagnosticStep.EXTRACTION, videoId, reason = "cancelled", elapsed = start.elapsedNow())
                throw e
            } catch (e: Exception) {
                diagnostics.logExtractionFailure(videoId, e, start.elapsedNow())
                // La bibliothèque garde la page YouTube lue pendant des heures et, avec une seule demande
                // permise, ne la relit pas après un rejet : un extracteur neuf la relit à la tentative suivante.
                if (e.httpStatus() == REJECTED_REQUEST && extractor.compareAndSet(current, newExtractor())) {
                    diagnostics.log(DiagnosticStep.CACHE, videoId, reason = "watch_page_dropped")
                }
                throw e
            }
        diagnostics.logAttempts(videoId, stream?.streamDiagnostics)
        diagnostics.log(
            DiagnosticStep.EXTRACTION,
            videoId,
            reason = if (stream == null) "no_stream" else "success",
            client = stream?.clientName,
            elapsed = start.elapsedNow(),
        )
        return if (stream == null) {
            Outcome.Failure(MusicError.STREAM_REFUSED)
        } else {
            Outcome.Success(stream.toStreamInfo())
        }
    }

    override suspend fun search(query: String): Outcome<SearchResults> =
        background {
            if (query.isBlank()) return@background Outcome.Success(SearchResults())
            coroutineScope {
                val catalog = async { catalog { innerTube.searchPage(query).toSearchResults() } }
                val albums = async { catalog { innerTube.searchPage(query, SearchFilter.ALBUMS).toAlbums() } }
                val songs =
                    preferred(
                        PRIMARY_PATIENCE,
                        primary = {
                            Outcome.Success(innerTube.searchPage(query, SearchFilter.SONGS).toSongResults())
                        },
                        fallback = { Outcome.Success(WebParser.search(webSearch(query = query)).toSongResults()) },
                        isEmpty = { it.tracks.isEmpty() },
                    )
                when (songs) {
                    is Outcome.Failure -> songs
                    is Outcome.Success ->
                        Outcome.Success(mergeSearch(songs.value, catalog.await(), albums.await()))
                }
            }
        }

    /** Une réponse de YouTube Music seul : au-delà de [CATALOG_PATIENCE], le reste de la recherche n'attend plus. */
    private suspend fun <T> catalog(call: suspend () -> T): Outcome<T> =
        withTimeoutOrNull(CATALOG_PATIENCE) { guarded { Outcome.Success(call()) } }
            ?: Outcome.Failure(MusicError.SOURCE_FAILURE)

    override suspend fun searchMore(continuation: String): Outcome<SearchResults> =
        background {
            val music = musicContinuation(continuation)
            Outcome.Success(
                if (music != null) {
                    innerTube.moreSearchResults(music).toSongResults()
                } else {
                    WebParser.search(webSearch(continuation = continuation)).toSongResults()
                },
            )
        }

    override suspend fun related(trackId: String): Outcome<List<Track>> =
        background {
            preferred(
                PRIMARY_PATIENCE,
                primary = {
                    val radio = innerTube.watchQueue(trackId, "RDAMVM$trackId")
                    Outcome.Success(radio.items.items.toRelated(trackId))
                },
                fallback = { Outcome.Success(webRelated(trackId)) },
                isEmpty = { it.isEmpty() },
            )
        }

    private suspend fun webRelated(trackId: String): List<Track> {
        val mix = WebParser.mix(webNext(trackId, "RD$trackId")).filter { it.id != trackId }
        return mix.ifEmpty { WebParser.related(webNext(trackId)).filter { it.id != trackId } }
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
                Outcome.Success(PlaylistPage(page.playlist.toDomain(), collectTracks(page.items, ::nextItems)))
            }
        }

    override suspend fun album(id: String): Outcome<AlbumPage> =
        background {
            val page = innerTube.albumPage(id)
            if (page == null) {
                Outcome.Failure(MusicError.SOURCE_FAILURE)
            } else {
                val songs = ItemsPage<YTItem>(page.songs, page.songsContinuation)
                Outcome.Success(albumPageOf(page.album.toDomain(), collectTracks(songs, ::nextItems)))
            }
        }

    /** Une page suivante en panne ne doit pas faire perdre les précédentes. */
    private suspend fun nextItems(token: PageContinuation): ItemsPage<YTItem>? =
        (guarded { Outcome.Success(innerTube.moreItems(token)) } as? Outcome.Success)?.value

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
        extractionTube.close()
        extractionClient.close()
        innerTube.close()
        httpClient.close()
    }
}

private const val MAX_ARTWORK_BYTES = 4 * 1024 * 1024

/**
 * Le seul client interrogé pour un flux : une demande, sans l'échelle de repli automatique de la
 * bibliothèque, lente et sans succès sur une vidéo refusée.
 */
private const val STREAM_CLIENT = "VISIONOS_0_1"

/** « Bad Request » : la demande elle-même est refusée, quel que soit le titre. */
private const val REJECTED_REQUEST = 400

private fun httpClient(interceptor: Interceptor?): HttpClient =
    HttpClient(OkHttp) {
        engine { config { interceptor?.let { addInterceptor(it) } } }
    }

/** Aucune connexion inactive n'est gardée. La langue et la région ne dépendent pas de ce client. */
internal fun extractionHttpClient(interceptor: Interceptor? = null): HttpClient =
    HttpClient(OkHttp) {
        engine {
            config {
                connectionPool(ConnectionPool(0, 1, TimeUnit.NANOSECONDS))
                interceptor?.let { addInterceptor(it) }
            }
        }
    }

/** Attente de YouTube Music avant de prendre la réponse, déjà en route, du YouTube classique. */
private val PRIMARY_PATIENCE = 2500.milliseconds

private val CATALOG_PATIENCE = 5.seconds

internal suspend fun <T> guardedOn(
    dispatcher: CoroutineDispatcher,
    call: suspend () -> Outcome<T>,
): Outcome<T> = withContext(dispatcher) { guarded { call() } }

internal inline fun <T> guarded(call: () -> Outcome<T>): Outcome<T> =
    try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failure(e.toMusicError())
    }

/** Vrai si le client qui sert les flux n'a pas eu de réponse : le verdict rendu ne dit alors rien du titre. */
private fun StreamResolveException.unanswered() =
    diagnostics?.attempts.orEmpty().any {
        it.clientName == YouTubeClient.VISIONOS_0_1.clientName && it.outcome.startsWith("request:")
    }

internal fun Throwable.toMusicError(): MusicError =
    when (if (this is StreamResolveException && !unanswered()) reason else null) {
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
