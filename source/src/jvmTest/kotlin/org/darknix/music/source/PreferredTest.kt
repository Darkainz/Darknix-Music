package org.darknix.music.source

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class PreferredTest {
    private val music = listOf("music")
    private val web = listOf("web")

    private fun answer(
        value: List<String>,
        after: Long = 0,
    ): suspend () -> Outcome<List<String>> =
        {
            delay(after)
            Outcome.Success(value)
        }

    private val silent: suspend () -> Outcome<List<String>> = { awaitCancellation() }
    private val broken: suspend () -> Outcome<List<String>> = { throw IOException("coupure") }

    private suspend fun TestScope.choose(
        primary: suspend () -> Outcome<List<String>>,
        fallback: suspend () -> Outcome<List<String>>,
    ) = preferred(1000.milliseconds, primary, fallback) { it.isEmpty() }

    @Test
    fun thePrimaryWinsEvenWhenTheFallbackIsFaster() =
        runTest {
            assertEquals(Outcome.Success(music), choose(answer(music, 500), answer(web, 100)))
            assertEquals(500, currentTime)
        }

    @Test
    fun aQuickPrimaryDoesNotWaitForTheFallback() =
        runTest {
            assertEquals(Outcome.Success(music), choose(answer(music, 100), silent))
            assertEquals(100, currentTime)
        }

    @Test
    fun anEmptyOrBrokenPrimaryCostsNoDelay() =
        runTest {
            assertEquals(Outcome.Success(web), choose(answer(emptyList()), answer(web, 300)))
            assertEquals(Outcome.Success(web), choose(broken, answer(web, 300)))
            assertEquals(600, currentTime)
        }

    @Test
    fun aSilentPrimaryIsAbandonedAfterThePatience() =
        runTest {
            assertEquals(Outcome.Success(web), choose(silent, answer(web, 300)))
            assertEquals(1000, currentTime)
        }

    @Test
    fun aLatePrimaryServesOnlyWhenTheFallbackFails() =
        runTest {
            assertEquals(Outcome.Success(music), choose(answer(music, 1500), broken))
        }

    @Test
    fun theFallbackFailureIsReportedWhenNothingAnswers() =
        runTest {
            assertEquals(Outcome.Failure(MusicError.NO_NETWORK), choose(answer(emptyList()), broken))
        }
}
