package org.darknix.music.source

import com.sun.net.httpserver.HttpServer
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import java.io.IOException
import java.net.InetSocketAddress
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

private const val WANTED = "wantedAAAAA"
private val CANDIDATES = listOf("candidate01", "candidate02", "candidate03", "candidate04")

private val track = Track(WANTED, "Song", listOf(Artist(null, "Band")), duration = 200.seconds)

private enum class Answer { PLAYABLE, REFUSED, AGE, BOT_CHECK, NO_NETWORK }

/** Répond à la place de YouTube : aucune requête ne sort. Note chaque demande de lecture et de recherche. */
private class FakeYouTube(
    /** Les demandes de lecture faites avec l'une des [badPages] premières pages sont rejetées (HTTP 400). */
    private val badPages: Int = 0,
    private val answer: (videoId: String, attempt: Int) -> Answer,
) : Interceptor {
    val players = mutableListOf<String>()
    var pages = 0
    var searches = 0
    val clientVersions = mutableSetOf<String>()

    /** Les corps des demandes de lecture et de recherche, pour la langue et la région envoyées. */
    val bodies = mutableListOf<String>()

    @Synchronized
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
        return when (request.url.encodedPath) {
            "/watch" -> {
                pages++
                response(chain, "text/html", PAGE)
            }
            "/youtubei/v1/player" -> {
                bodies += body
                val id = checkNotNull(VIDEO_ID.find(body)).groupValues[1]
                players += id
                CLIENT_VERSION.find(body)?.let { clientVersions += it.groupValues[1] }
                if (pages <= badPages) return response(chain, "application/json", "{}", code = 400)
                val answer = answer(id, players.count { it == id })
                if (answer == Answer.NO_NETWORK) throw IOException("offline")
                response(chain, "application/json", player(id, answer))
            }
            "/youtubei/v1/search" -> {
                bodies += body
                searches++
                response(chain, "application/json", SEARCH)
            }
            else -> response(chain, "text/plain", "", code = 404)
        }
    }

    private fun response(
        chain: Interceptor.Chain,
        type: String,
        body: String,
        code: Int = 200,
    ) = Response
        .Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("fake")
        .header("Content-Type", type)
        .body(body.toResponseBody(type.toMediaType()))
        .build()

    private fun player(
        id: String,
        answer: Answer,
    ): String {
        val status =
            when (answer) {
                Answer.PLAYABLE -> "OK"
                Answer.REFUSED -> "UNPLAYABLE"
                Answer.AGE -> "AGE_CHECK_REQUIRED"
                else -> "LOGIN_REQUIRED"
            }
        val streaming =
            if (answer != Answer.PLAYABLE) {
                ""
            } else {
                ""","streamingData":{"expiresInSeconds":"21540","adaptiveFormats":[{"itag":251,
                "url":"https://rr1.googlevideo.com/videoplayback?id=1","mimeType":"audio/webm; codecs=\"opus\"",
                "bitrate":130000,"contentLength":"1000","audioQuality":"AUDIO_QUALITY_MEDIUM",
                "audioSampleRate":"48000","quality":"tiny"},{"itag":139,
                "url":"https://rr1.googlevideo.com/videoplayback?id=small","mimeType":"audio/mp4; codecs=\"mp4a.40.5\"",
                "bitrate":49000,"contentLength":"400","audioQuality":"AUDIO_QUALITY_LOW",
                "audioSampleRate":"22050","quality":"tiny"}]}"""
            }
        return """{"playabilityStatus":{"status":"$status"},"videoDetails":{"videoId":"$id"}$streaming}"""
    }

    private companion object {
        val VIDEO_ID = Regex("\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\"")
        val CLIENT_VERSION = Regex("\"clientVersion\"\\s*:\\s*\"([0-9.]+)\"")
        val PAGE =
            "<html><script>ytcfg.set({\"VISITOR_DATA\":\"visitor\",\"INNERTUBE_CLIENT_VERSION\":\"2.20260101.00.00\"," +
                "\"PLAYER_JS_URL\":\"/s/player/abcdef12/player_ias.vflset/en_US/base.js\",\"STS\":20000});</script></html>"
        val SEARCH =
            CANDIDATES.joinToString(",", "{\"contents\":[", "]}") { id ->
                """{"videoRenderer":{"videoId":"$id","title":{"simpleText":"Band - Song"},
                "lengthText":{"simpleText":"3:20"},"ownerText":{"simpleText":"Band"}}}"""
            }
    }
}

private fun source(
    youtube: FakeYouTube,
    quality: () -> StreamQuality = { StreamQuality.HIGH },
    locale: Locale = Locale.US,
) = YouTubeMusicSource(quality, org.darknix.music.domaine.Diagnostics.NONE, locale, youtube)

class ExtractionRequestsTest {
    private fun stream(
        youtube: FakeYouTube,
        wanted: Track = track,
    ): Outcome<StreamInfo> =
        source(youtube).use {
            runBlocking { it.stream(wanted) }
        }

    @Test
    fun aPlayableTrackCostsOneRequestToTheChosenClient() {
        val youtube = FakeYouTube { _, _ -> Answer.PLAYABLE }

        assertIs<Outcome.Success<StreamInfo>>(stream(youtube))

        assertEquals(listOf(WANTED), youtube.players)
        assertEquals(setOf("0.1"), youtube.clientVersions)
        assertEquals(1 to 0, youtube.pages to youtube.searches)
    }

    @Test
    fun aRefusedOriginalIsAskedTwiceThenReplaced() {
        val youtube = FakeYouTube { id, _ -> if (id == WANTED) Answer.REFUSED else Answer.PLAYABLE }

        assertIs<Outcome.Success<StreamInfo>>(stream(youtube))

        assertEquals(listOf(WANTED, WANTED, CANDIDATES[0]), youtube.players)
        assertEquals(1 to 1, youtube.pages to youtube.searches)
    }

    @Test
    fun whenEveryCandidateIsRefusedEachIsAskedOnce() {
        val youtube = FakeYouTube { _, _ -> Answer.REFUSED }

        assertEquals(Outcome.Failure(MusicError.STREAM_REFUSED), stream(youtube))

        assertEquals(listOf(WANTED, WANTED) + CANDIDATES.take(3), youtube.players)
        assertEquals(1 to 1, youtube.pages to youtube.searches)
    }

    @Test
    fun aRefusedTopicUploadIsAskedOnlyOnce() {
        val youtube = FakeYouTube { _, _ -> Answer.REFUSED }

        stream(youtube, track.copy(artists = listOf(Artist(null, "Band - Topic"))))

        assertEquals(listOf(WANTED) + CANDIDATES.take(3), youtube.players)
    }

    @Test
    fun anAgeRestrictedVideoIsStillARefusal() {
        val youtube = FakeYouTube { _, _ -> Answer.AGE }

        assertEquals(Outcome.Failure(MusicError.STREAM_REFUSED), stream(youtube))

        assertEquals(listOf(WANTED, WANTED) + CANDIDATES.take(3), youtube.players)
    }

    @Test
    fun theSecondAttemptCanSucceed() {
        val youtube = FakeYouTube { _, attempt -> if (attempt == 1) Answer.REFUSED else Answer.PLAYABLE }

        assertIs<Outcome.Success<StreamInfo>>(stream(youtube))

        assertEquals(listOf(WANTED, WANTED), youtube.players)
        assertEquals(0, youtube.searches)
    }

    @Test
    fun aNetworkErrorIsNeitherRetriedNorReplacedHere() {
        val youtube = FakeYouTube { _, _ -> Answer.NO_NETWORK }

        assertEquals(Outcome.Failure(MusicError.NO_NETWORK), stream(youtube))

        assertEquals(listOf(WANTED), youtube.players)
        assertEquals(0, youtube.searches)
    }

    @Test
    fun aNetworkErrorOnACandidateStopsTheSubstitution() {
        val youtube = FakeYouTube { id, _ -> if (id == WANTED) Answer.REFUSED else Answer.NO_NETWORK }

        assertEquals(Outcome.Failure(MusicError.NO_NETWORK), stream(youtube))

        assertEquals(listOf(WANTED, WANTED, CANDIDATES[0]), youtube.players)
    }

    @Test
    fun aSignInDemandWithoutAgeGateIsNotARefusal() {
        val youtube = FakeYouTube { _, _ -> Answer.BOT_CHECK }

        assertEquals(Outcome.Failure(MusicError.SOURCE_FAILURE), stream(youtube))

        assertEquals(listOf(WANTED), youtube.players)
        assertEquals(0, youtube.searches)
    }

    @Test
    fun aRejectedRequestDropsTheStoredPage() {
        val youtube = FakeYouTube(badPages = 1) { _, _ -> Answer.PLAYABLE }

        source(youtube).use {
            runBlocking {
                assertEquals(Outcome.Failure(MusicError.SOURCE_FAILURE), it.stream(track))
                assertIs<Outcome.Success<StreamInfo>>(it.stream(track))
                assertIs<Outcome.Success<StreamInfo>>(it.stream(track))
            }
        }

        // Une page neuve après le rejet, puis de nouveau gardée.
        assertEquals(2, youtube.pages)
        assertEquals(0, youtube.searches)
    }

    @Test
    fun aQualityChangeAppliesFromTheNextLoad() {
        var quality = StreamQuality.HIGH
        source(FakeYouTube { _, _ -> Answer.PLAYABLE }, { quality }).use {
            runBlocking {
                suspend fun url() = assertIs<Outcome.Success<StreamInfo>>(it.stream(track)).value.url

                assertContains(url(), "id=1")
                quality = StreamQuality.LOW
                assertContains(url(), "id=small")
            }
        }
    }

    @Test
    fun youTubeGetsTheSystemLanguageWhateverTheInterfaceUses() {
        val before = Locale.getDefault()
        // La langue choisie dans l'application, qui remplace celle par défaut du processus.
        Locale.setDefault(Locale.JAPAN)
        try {
            val youtube = FakeYouTube { id, _ -> if (id == WANTED) Answer.REFUSED else Answer.PLAYABLE }

            source(youtube, locale = Locale.CANADA_FRENCH).use { runBlocking { it.stream(track) } }

            // Demandes de lecture et recherche de remplacement comprises.
            assertEquals(1, youtube.searches)
            youtube.bodies.forEach {
                assertContains(it, "\"hl\":\"fr-CA\"")
                assertContains(it, "\"gl\":\"CA\"")
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun theExtractionClientDoesNotReuseConnections() {
        val ports = mutableListOf<Int>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            ports += exchange.remoteAddress.port
            exchange.sendResponseHeaders(200, 2)
            exchange.responseBody.use { it.write("ok".toByteArray()) }
        }
        server.start()
        try {
            extractionHttpClient().use { client ->
                runBlocking {
                    repeat(3) {
                        client.prepareGet("http://127.0.0.1:${server.address.port}/").execute { it.bodyAsText() }
                    }
                }
            }
        } finally {
            server.stop(0)
        }

        assertEquals(3, ports.distinct().size)
    }
}
