package org.darknix.music.paroles

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.Interceptor
import org.darknix.music.domaine.APP_VERSION
import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PROJECT_URL
import org.darknix.music.domaine.Track
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Paroles synchronisées de LRCLIB. À n'appeler que lorsque l'utilisateur demande les paroles : le titre,
 * l'artiste, l'album et la durée sont alors envoyés à lrclib.net. `track.duration` doit être la durée jouée,
 * qui diffère de celle de la piste quand une autre vidéo la remplace : sans durée, rien n'est demandé.
 *
 * Les réponses, « pas de paroles » comprises, restent en mémoire ; les pannes non. Rien n'est journalisé.
 */
class LrclibLyricsProvider internal constructor(
    /** Réservé aux tests : répond à la place du réseau. */
    interceptor: Interceptor?,
    private val clock: TimeSource,
) : LyricsProvider,
    AutoCloseable {
    constructor() : this(null, TimeSource.Monotonic)

    private val client =
        HttpClient(OkHttp) {
            engine {
                config {
                    callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    interceptor?.let { addInterceptor(it) }
                }
            }
        }

    /** LRCLIB demande des requêtes l'une après l'autre ; protège aussi le cache et l'attente. */
    private val lock = Mutex()

    private val cache =
        object : LinkedHashMap<List<LyricsQuery>, Answer>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<List<LyricsQuery>, Answer>) = size > CACHE_SIZE
        }

    /** Fin de l'attente imposée par le dernier « Retry-After ». */
    private var blockedUntil: TimeMark? = null

    override suspend fun find(track: Track): Outcome<Lyrics?> =
        withContext(Dispatchers.Default) {
            val queries = lyricsQueries(track)
            if (queries.isEmpty()) return@withContext Outcome.Success(null)
            // À la seconde près : la durée mesurée par le lecteur varie d'une écoute à l'autre.
            val key = queries.map { it.copy(duration = it.durationSeconds.toDouble()) }
            lock.withLock {
                cache[key]?.let { return@withLock Outcome.Success(it.lyrics) }
                try {
                    val lyrics = queries.firstNotNullOfOrNull { lookUp(it) }?.lyrics
                    cache[key] = Answer(lyrics)
                    Outcome.Success(lyrics)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    Outcome.Failure(MusicError.NO_NETWORK)
                } catch (e: Exception) {
                    // Refus ou réponse illisible. Le message peut contenir l'adresse demandée : il est perdu ici.
                    Outcome.Failure(MusicError.SOURCE_FAILURE)
                }
            }
        }

    /**
     * La réponse de LRCLIB pour [query] : des paroles, un morceau instrumental (réponse sans paroles), ou
     * null si aucune fiche ne convient.
     */
    private suspend fun lookUp(query: LyricsQuery): Answer? {
        val exact =
            request("/api/get", query, "duration" to query.durationSeconds.toString(), "album_name" to query.album)
        if (exact != null) {
            val record = exact.jsonObject
            if (record.fits(query)) record.answer()?.let { return it }
        }
        // Sans l'album : la recherche est là pour les fiches rangées autrement.
        val found = request("/api/search", query) ?: throw IllegalStateException()
        return found.jsonArray
            .filterIsInstance<JsonObject>()
            .filter { record ->
                val title = record.text("trackName")
                val artist = record.text("artistName")
                title != null && artist != null && query.isSameSong(title, artist) && record.fits(query)
            }.sortedBy { abs(it.seconds()!! - query.duration) }
            .firstNotNullOfOrNull { it.answer() }
    }

    /** Le corps de la réponse ; null si LRCLIB n'a rien (404). Toute autre issue lève une exception. */
    private suspend fun request(
        path: String,
        query: LyricsQuery,
        vararg more: Pair<String, String?>,
    ): JsonElement? {
        check(blockedUntil?.hasNotPassedNow() != true)
        val response =
            client.get(BASE_URL + path) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                parameter("track_name", query.title)
                parameter("artist_name", query.artist)
                more.forEach { (name, value) -> parameter(name, value) }
            }
        return when (response.status) {
            HttpStatusCode.OK -> Json.parseToJsonElement(response.bodyAsText())
            HttpStatusCode.NotFound -> null
            else -> {
                holdBack(response)
                throw IllegalStateException()
            }
        }
    }

    private fun holdBack(response: HttpResponse) {
        val asked = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()
        val wait =
            asked ?: if (response.status == HttpStatusCode.TooManyRequests) DEFAULT_WAIT_SECONDS else return
        blockedUntil = clock.markNow() + wait.seconds
    }

    override fun close() = client.close()
}

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.seconds(): Double? = (this["duration"] as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.fits(query: LyricsQuery) = seconds()?.let(query::fitsDuration) == true

/** Null pour une fiche sans paroles synchronisées lisibles. */
private fun JsonObject.answer(): Answer? {
    if ((this["instrumental"] as? JsonPrimitive)?.booleanOrNull == true) return Answer(null)
    return text("syncedLyrics")?.let(::parseLrc)?.let(::Answer)
}

/** Une réponse à retenir ; [lyrics] est null pour un morceau sans paroles. */
private class Answer(
    val lyrics: Lyrics?,
)

private const val BASE_URL = "https://lrclib.net"

/** LRCLIB demande le nom, la version et la page de l'application. Rien sur l'appareil ni sur la personne. */
private const val USER_AGENT = "DarknixMusic/$APP_VERSION ($PROJECT_URL)"

private const val TIMEOUT_SECONDS = 15L
private const val DEFAULT_WAIT_SECONDS = 60L
private const val CACHE_SIZE = 100
