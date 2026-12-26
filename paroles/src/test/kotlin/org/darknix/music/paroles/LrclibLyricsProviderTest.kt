package org.darknix.music.paroles

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.darknix.music.domaine.APP_VERSION
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.LyricLine
import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.Track
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private fun track(
    title: String = "Ma chanson",
    artist: String = "Le Groupe",
    seconds: Int? = 200,
) = Track("id", title, listOfNotNull(artist.ifEmpty { null }?.let { Artist(null, it) }), duration = seconds?.seconds)

private fun record(
    title: String = "Ma chanson",
    artist: String = "Le Groupe",
    duration: Double = 200.0,
    synced: String? = "[00:01.00] un",
    instrumental: Boolean = false,
): String {
    val lyrics = synced?.let { "\"" + it.replace("\n", "\\n") + "\"" }
    return """{"id":1,"trackName":"$title","artistName":"$artist","albumName":"A","duration":$duration,""" +
        """"instrumental":$instrumental,"plainLyrics":"un","syncedLyrics":$lyrics}"""
}

private val found = Outcome.Success<Lyrics?>(Lyrics(listOf(LyricLine(1.seconds, "un"))))
private val none = Outcome.Success<Lyrics?>(null)
private val offline = Outcome.Failure(MusicError.NO_NETWORK)
private val failed = Outcome.Failure(MusicError.SOURCE_FAILURE)

private class Reply(
    val status: Int,
    val body: String,
    val retryAfter: String? = null,
)

private val missing = Reply(404, """{"name":"TrackNotFound","statusCode":404}""")

private fun ok(body: String) = Reply(200, body)

/** Répond à la place de LRCLIB et retient les requêtes. */
private class FakeServer(
    var respond: (Request) -> Reply,
) : Interceptor {
    val requests = mutableListOf<Request>()
    val paths get() = requests.map { it.url.encodedPath }
    val clock = TestTimeSource()
    val provider = LrclibLyricsProvider(this, clock)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        requests += request
        val reply = respond(request)
        return Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(reply.status)
            .message("test")
            .apply { reply.retryAfter?.let { header("Retry-After", it) } }
            .body(reply.body.toResponseBody("application/json".toMediaType()))
            .build()
    }
}

/** La fiche exacte pour « get », les fiches données pour « search ». */
private fun server(
    exact: Reply = missing,
    vararg searched: String,
) = FakeServer { if (it.url.encodedPath == "/api/get") exact else ok(searched.joinToString(",", "[", "]")) }

class LrclibLyricsProviderTest {
    @Test
    fun anExactMatchNeedsOneIdentifiedRequest() =
        runTest {
            val server = server(ok(record()))

            assertEquals(found, server.provider.find(track().copy(album = Album(null, "L'album"))))

            val request = server.requests.single()
            assertEquals("https://lrclib.net/api/get", request.url.toString().substringBefore('?'))
            assertEquals("Ma chanson", request.url.queryParameter("track_name"))
            assertEquals("Le Groupe", request.url.queryParameter("artist_name"))
            assertEquals("L'album", request.url.queryParameter("album_name"))
            assertEquals("200", request.url.queryParameter("duration"))
            assertEquals(
                "DarknixMusic/$APP_VERSION (https://github.com/Darkainz/Darknix-Music)",
                request.header("User-Agent"),
            )
        }

    @Test
    fun otherwiseTheSearchResultWithTheClosestDurationIsTaken() =
        runTest {
            val server =
                server(
                    missing,
                    record(duration = 201.5, synced = "[00:01.00] loin"),
                    record(artist = "Le Groupe, Invité", duration = 200.4),
                )

            assertEquals(found, server.provider.find(track()))
            assertEquals(listOf("/api/get", "/api/search"), server.paths)
            assertNull(
                server.requests
                    .last()
                    .url
                    .queryParameter("duration"),
            )
        }

    @Test
    fun resultsForAnotherSongArtistOrDurationAreRefused() =
        runTest {
            val server =
                server(
                    missing,
                    record(duration = 202.5),
                    record(duration = 197.4),
                    record(title = "Ma chanson (Live)"),
                    record(title = "Ma chanson - Remix"),
                    record(artist = "Autre Groupe"),
                    record(synced = null),
                )

            assertEquals(none, server.provider.find(track()))
        }

    @Test
    fun anExactRecordWithoutSyncedLyricsLeadsToTheSearch() =
        runTest {
            val server = server(ok(record(synced = null)), record())

            assertEquals(found, server.provider.find(track()))
        }

    @Test
    fun anInstrumentalHasNoLyricsAndIsNotSearched() =
        runTest {
            val server = server(ok(record(synced = null, instrumental = true)), record())

            assertEquals(none, server.provider.find(track()))
            assertEquals(listOf("/api/get"), server.paths)
        }

    @Test
    fun theNamesAreCleanedBeforeBeingSent() =
        runTest {
            val server = server(ok(record()))

            server.provider.find(track("Le Groupe - Ma Chanson (Official Video)", "Le Groupe - Topic"))

            val url = server.requests.single().url
            assertEquals("ma chanson", url.queryParameter("track_name"))
            assertEquals("Le Groupe", url.queryParameter("artist_name"))
        }

    @Test
    fun aTitleThatNeedsNoCleaningIsSentUnchanged() =
        runTest {
            val server = server(ok(record(title = "Toi & moi, encore")))

            assertEquals(found, server.provider.find(track("Toi & moi, encore")))
            assertEquals(
                "Toi & moi, encore",
                server.requests
                    .single()
                    .url
                    .queryParameter("track_name"),
            )
        }

    @Test
    fun onAnotherChannelTheTitleNamesTheArtist() =
        runTest {
            val server = server(ok(record()))

            assertEquals(found, server.provider.find(track("Le Groupe - Ma chanson [Official Audio]", "Un label")))

            val url = server.requests.single().url
            assertEquals("Le Groupe", url.queryParameter("artist_name"))
            assertEquals("ma chanson", url.queryParameter("track_name"))
        }

    @Test
    fun nothingIsAskedWithoutArtistOrPlayedDuration() =
        runTest {
            val server = server(ok(record()))

            assertEquals(none, server.provider.find(track(artist = "")))
            assertEquals(none, server.provider.find(track(seconds = null)))
            assertEquals(none, server.provider.find(track(seconds = 3601)))
            assertEquals(emptyList(), server.requests)
        }

    @Test
    fun answersIncludingNoLyricsAreAskedOnce() =
        runTest {
            val server = server(missing)

            assertEquals(none, server.provider.find(track()))
            assertEquals(none, server.provider.find(track()))
            assertEquals(2, server.requests.size)

            server.respond = { ok(record(title = "Autre")) }
            assertEquals(found, server.provider.find(track("Autre")))
            assertEquals(found, server.provider.find(track("Autre")))
            assertEquals(3, server.requests.size)
        }

    @Test
    fun aNetworkFailureIsNotRememberedAsNoLyrics() =
        runTest {
            val server = FakeServer { throw IOException("hors ligne") }

            assertEquals(offline, server.provider.find(track()))

            server.respond = { ok(record()) }
            assertEquals(found, server.provider.find(track()))
        }

    @Test
    fun aBrokenAnswerIsAFailureAndIsNotRemembered() =
        runTest {
            val broken = listOf(Reply(200, "<html>"), Reply(200, "[]"), Reply(500, "{}"), Reply(400, "erreur"))
            val server = server()

            for (reply in broken) {
                server.respond = { reply }
                assertEquals(failed, server.provider.find(track()), reply.body)
            }
            server.respond = { if (it.url.encodedPath == "/api/get") missing else ok("{}") }
            assertEquals(failed, server.provider.find(track()))
            server.respond = { ok(record()) }
            assertEquals(found, server.provider.find(track()))
        }

    @Test
    fun brokenLyricsCountAsNoLyrics() =
        runTest {
            val server = server(ok(record(synced = "n'importe quoi")), """{"duration":"?"}""", "7")

            assertEquals(none, server.provider.find(track()))
        }

    @Test
    fun aTooManyRequestsAnswerIsObeyedBeforeAskingAgain() =
        runTest {
            val server = FakeServer { Reply(429, "{}", retryAfter = "30") }

            assertEquals(failed, server.provider.find(track()))
            server.respond = { ok(record()) }
            server.clock += 29.seconds
            assertEquals(failed, server.provider.find(track()))
            assertEquals(failed, server.provider.find(track("Autre")))
            assertEquals(1, server.requests.size)

            server.clock += 1.seconds
            assertEquals(found, server.provider.find(track()))
        }

    @Test
    fun withoutAReadableRetryAfterAMinuteIsWaited() =
        runTest {
            val server = FakeServer { Reply(429, "{}") }

            server.provider.find(track())
            server.respond = { ok(record()) }
            server.clock += 59.seconds
            assertEquals(failed, server.provider.find(track()))
            server.clock += 1.seconds
            assertEquals(found, server.provider.find(track()))
        }
}
