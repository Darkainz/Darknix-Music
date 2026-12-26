package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.source.ReleaseSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private class FakeReleases(
    var answer: Outcome<String?> = Outcome.Success("v0.2.0"),
) : ReleaseSource {
    var requests = 0

    override suspend fun latestTag(): Outcome<String?> {
        requests++
        return answer
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateCheckTest {
    private val releases = FakeReleases()
    private val store = MapStore()
    private var now = 1_000_000_000L

    private fun pass(time: Duration) {
        now += time.inWholeMilliseconds
    }

    /** Une instance neuve sur les mêmes réglages : comme après un redémarrage. */
    private fun TestScope.started(): UpdateCheck {
        val check = UpdateCheck(releases, Preferences(store), backgroundScope, "0.1.0") { now }
        check.run()
        runCurrent()
        return check
    }

    private fun TestScope.again(check: UpdateCheck) {
        check.run()
        runCurrent()
    }

    @Test
    fun aNewerReleaseIsAnnounced() =
        runTest {
            assertEquals("0.2.0", started().newVersion)
        }

    @Test
    fun onlyAStrictlyNewerNumberIsAnnounced() {
        assertNull(newerVersion("v0.1.0", "0.1.0"))
        assertNull(newerVersion("0.1", "0.1.0"))
        assertNull(newerVersion("v0.0.9", "0.1.0"))
        assertNull(newerVersion("nightly", "0.1.0"))
        assertNull(newerVersion("", "0.1.0"))
        assertNull(newerVersion("v1.x", "0.1.0"))
        assertNull(newerVersion("v99999999999999999999", "0.1.0"))
        assertEquals("0.10.0", newerVersion("v0.10.0", "0.9.0"))
        assertEquals("1.0", newerVersion("V1.0", "0.9.9"))
        assertEquals("0.2.0-hotfix", newerVersion("v0.2.0-hotfix", "0.1.0"))
    }

    @Test
    fun githubIsAskedAtMostOnceADayEvenAcrossRestarts() =
        runTest {
            val check = started()
            pass(23.hours)
            again(check)
            assertEquals("0.2.0", started().newVersion)
            assertEquals(1, releases.requests)

            pass(1.hours)
            again(check)
            assertEquals(2, releases.requests)
        }

    @Test
    fun aClockSetBackDoesNotBlockTheCheck() =
        runTest {
            val check = started()
            now -= 1.seconds.inWholeMilliseconds
            again(check)

            assertEquals(2, releases.requests)
        }

    @Test
    fun aFailureSaysNothingAndWaitsForTheNextDay() =
        runTest {
            releases.answer = Outcome.Failure(MusicError.NO_NETWORK)
            val check = started()
            again(check)

            assertNull(check.newVersion)
            assertEquals(1, releases.requests)
        }

    @Test
    fun aFailureKeepsWhatWasKnownAndAWithdrawnReleaseForgetsIt() =
        runTest {
            val check = started()

            releases.answer = Outcome.Failure(MusicError.NO_NETWORK)
            pass(24.hours)
            again(check)
            assertEquals("0.2.0", check.newVersion)

            releases.answer = Outcome.Success(null)
            pass(24.hours)
            again(check)
            assertNull(check.newVersion)
        }

    @Test
    fun turnedOffNothingIsAskedNorShownUntilTurnedOnAgain() =
        runTest {
            val check = started()

            check.enable(false)
            pass(48.hours)
            again(check)
            assertNull(check.newVersion)
            assertNull(started().newVersion)
            assertEquals(1, releases.requests)

            check.enable(true)
            runCurrent()
            assertEquals("0.2.0", check.newVersion)
            assertEquals(2, releases.requests)
        }

    @Test
    fun theApplicationChecksWhenItStartsAndWhenItComesBack() =
        runTest {
            val preferences = Preferences(store)
            val state = AppState(FakeSource(), backgroundScope, preferences = preferences, releases = releases)
            runCurrent()
            assertEquals(1, releases.requests)

            // Le même jour : rien de plus.
            state.setForeground(true)
            runCurrent()
            assertEquals(1, releases.requests)

            // La dernière demande date : le retour au premier plan la refait.
            preferences.rememberUpdateCheck(0)
            state.setForeground(true)
            runCurrent()
            assertEquals(2, releases.requests)
        }
}
