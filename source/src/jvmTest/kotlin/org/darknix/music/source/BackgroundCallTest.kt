package org.darknix.music.source

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class BackgroundCallTest {
    @Test
    fun theCallRunsOnTheGivenDispatcher() =
        runTest {
            val background = StandardTestDispatcher(testScheduler)
            var used: ContinuationInterceptor? = null
            guardedOn(background) {
                used = currentCoroutineContext()[ContinuationInterceptor]
                Outcome.Success(Unit)
            }

            assertSame(background, used)
        }

    @Test
    fun anExceptionBecomesAFailureWithoutItsMessage() =
        runTest {
            val result = guardedOn<Unit>(StandardTestDispatcher(testScheduler)) { error("https://secret") }

            assertEquals(Outcome.Failure(MusicError.SOURCE_FAILURE), result)
        }
}
