package org.darknix.music.source

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.darknix.music.domaine.APP_VERSION
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PROJECT_URL
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Répond à la place de GitHub : aucune requête ne sort. */
private class FakeGitHub(
    private val code: Int = 200,
    private val body: String = "{}",
    private val offline: Boolean = false,
) : Interceptor {
    val requests = mutableListOf<Request>()

    override fun intercept(chain: Interceptor.Chain): Response {
        requests += chain.request()
        if (offline) throw IOException("offline")
        return Response
            .Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("fake")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }
}

class GitHubReleasesTest {
    private fun latest(github: FakeGitHub) =
        GitHubReleases(github).use { releases -> runBlocking { releases.latestTag() } }

    @Test
    fun theLatestReleaseGivesItsTagAndOnlyTheAppIsNamed() {
        val github = FakeGitHub(body = """{"tag_name":"v0.2.0","html_url":"https://example.invalid"}""")

        assertEquals(Outcome.Success("v0.2.0"), latest(github))

        val request = github.requests.single()
        assertEquals(
            "https://api.github.com/repos/Darkainz/Darknix-Music/releases/latest",
            request.url.toString(),
        )
        assertEquals("DarknixMusic/$APP_VERSION ($PROJECT_URL)", request.header("User-Agent"))
        assertNull(request.header("Authorization"))
    }

    @Test
    fun noReleaseIsNotAFailure() {
        assertEquals(Outcome.Success(null), latest(FakeGitHub(code = 404)))
    }

    @Test
    fun aRefusalAnUnreadableAnswerOrNoNetworkAreFailures() {
        val failure = Outcome.Failure(MusicError.SOURCE_FAILURE)
        assertEquals(failure, latest(FakeGitHub(code = 403)))
        assertEquals(failure, latest(FakeGitHub(body = "<html>")))
        assertEquals(failure, latest(FakeGitHub(body = """{"tag_name":null}""")))
        assertEquals(Outcome.Failure(MusicError.NO_NETWORK), latest(FakeGitHub(offline = true)))
    }
}
