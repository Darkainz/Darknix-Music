package org.darknix.music.lecteur

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.MusicError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class QueuePlaybackControllerTest {
    private val engine = FakeEngine()
    private val source = FakeSource()
    private val tracks = listOf("a", "b", "c", "d", "e").map(::track)

    private fun TestScope.controller() = QueuePlaybackController(engine, source, backgroundScope)

    /** Laisse passer les délais de réessai. */
    private fun TestScope.settle() {
        advanceTimeBy(1.minutes)
        runCurrent()
    }

    private fun TestScope.emit(
        status: PlaybackStatus,
        trackId: String? = engine.state.value.trackId,
    ) {
        engine.emit(status, trackId)
        settle()
    }

    private val QueuePlaybackController.currentId get() =
        state.value.queue.current
            ?.id

    @Test
    fun playsTheChosenTrackAndReportsEngineState() =
        runTest {
            val player = controller()
            player.playAll(tracks, 1)
            settle()
            emit(PlaybackStatus.PLAYING)

            assertEquals(listOf("b"), engine.loads)
            assertEquals(PlaybackStatus.PLAYING, player.state.value.status)
            assertNull(player.state.value.error)
        }

    @Test
    fun advancesOnceWhenATrackEnds() =
        runTest {
            val player = controller()
            player.playAll(tracks)
            settle()
            emit(PlaybackStatus.ENDED)
            emit(PlaybackStatus.ENDED, "a")

            assertEquals(listOf("a", "b"), engine.loads)
            assertEquals("b", player.currentId)
        }

    @Test
    fun ignoresStaleEngineEvents() =
        runTest {
            val player = controller()
            player.playAll(tracks, 2)
            settle()
            emit(PlaybackStatus.ENDED, "a")
            engine.emit(PlaybackStatus.FAILED, "b", error = MusicError.STREAM_REFUSED)
            settle()

            assertEquals(listOf("c"), engine.loads)
            assertEquals("c", player.currentId)
        }

    @Test
    fun retriesTransientSourceFailures() =
        runTest {
            val player = controller()
            source.fail("a", MusicError.SOURCE_FAILURE, times = 2)
            player.playAll(tracks)
            settle()

            assertEquals(listOf("a", "a", "a"), source.requests)
            assertEquals(listOf("a"), engine.loads)
            assertNull(player.state.value.error)
        }

    @Test
    fun skipsARefusedTrackWithoutRetrying() =
        runTest {
            val player = controller()
            source.fail("a", MusicError.STREAM_REFUSED)
            player.playAll(tracks)
            settle()

            assertEquals(listOf("a", "b"), source.requests)
            assertEquals("b", player.currentId)
            assertEquals(MusicError.STREAM_REFUSED, player.state.value.error)
        }

    @Test
    fun stopsAfterThreeFailedTracksThenResumeTriesAgain() =
        runTest {
            val player = controller()
            listOf("a", "b", "c").forEach { source.fail(it, MusicError.STREAM_REFUSED, times = 1) }
            player.playAll(tracks)
            settle()

            assertEquals(listOf("a", "b", "c"), source.requests)
            assertEquals(PlaybackStatus.FAILED, player.state.value.status)
            assertEquals(MusicError.TOO_MANY_UNAVAILABLE, player.state.value.error)

            player.resume()
            settle()
            assertEquals(listOf("c"), engine.loads)
            assertNull(player.state.value.error)
        }

    @Test
    fun aMissingPlayerStopsWithoutRetryingOrSkipping() =
        runTest {
            val player = controller()
            player.playAll(tracks)
            settle()
            engine.emit(PlaybackStatus.FAILED, "a", error = MusicError.PLAYER_UNAVAILABLE)
            settle()

            assertEquals(listOf("a"), source.requests)
            assertEquals("a", player.currentId)
            assertEquals(PlaybackStatus.FAILED, player.state.value.status)
            assertEquals(MusicError.PLAYER_UNAVAILABLE, player.state.value.error)
        }

    @Test
    fun aPlayedTrackResetsTheFailureCount() =
        runTest {
            val player = controller()
            listOf("a", "b", "d").forEach { source.fail(it, MusicError.STREAM_REFUSED) }
            player.playAll(tracks)
            settle()
            emit(PlaybackStatus.PLAYING)
            emit(PlaybackStatus.ENDED)

            assertEquals(listOf("c", "e"), engine.loads)
            assertEquals(MusicError.STREAM_REFUSED, player.state.value.error)
        }

    @Test
    fun staysOnTheTrackWithoutNetwork() =
        runTest {
            val player = controller()
            source.fail("a", MusicError.NO_NETWORK, times = 3)
            player.playAll(tracks)
            settle()

            assertEquals("a", player.currentId)
            assertEquals(PlaybackStatus.FAILED, player.state.value.status)
            assertEquals(MusicError.NO_NETWORK, player.state.value.error)

            player.resume()
            settle()
            assertEquals(listOf("a"), engine.loads)
        }

    @Test
    fun engineFailureRefetchesTheStreamAndResumesAtThePosition() =
        runTest {
            val player = controller()
            player.playAll(tracks)
            settle()
            engine.emit(PlaybackStatus.PLAYING, position = 10.seconds)
            runCurrent()
            emit(PlaybackStatus.FAILED)

            assertEquals(listOf("a", "a"), engine.loads)
            assertEquals(listOf(10.seconds), engine.seeks)
            assertEquals("a", player.currentId)
        }

    @Test
    fun anEngineThatAlwaysFailsEndsWithTooManyFailures() =
        runTest {
            val player = controller()
            engine.failImmediately = true
            player.playAll(tracks)
            settle()

            assertEquals(listOf("a", "a", "a", "b", "b", "b", "c", "c", "c"), engine.loads)
            assertEquals(MusicError.TOO_MANY_FAILURES, player.state.value.error)
        }

    @Test
    fun jumpingCancelsTheFetchInProgress() =
        runTest {
            val player = controller()
            source.latency = 5.seconds
            player.playAll(tracks)
            runCurrent()
            player.next()
            settle()

            assertEquals(listOf("a", "b"), source.requests)
            assertEquals(listOf("b"), source.completed)
            assertEquals(listOf("b"), engine.loads)
        }

    @Test
    fun pauseAndSeekWhileLoadingAreApplied() =
        runTest {
            val player = controller()
            source.latency = 5.seconds
            player.playAll(tracks)
            runCurrent()
            player.pause()
            player.seekTo(7.seconds)
            settle()

            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
            assertEquals(listOf(7.seconds), engine.seeks)
        }

    @Test
    fun aSystemPauseWithNoTrackLoadedIsKept() =
        runTest {
            val player = controller()
            source.latency = 5.seconds
            player.playAll(tracks)
            runCurrent()
            engine.pauseRequests.tryEmit(Unit)
            runCurrent()
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
            settle()

            assertEquals(PlaybackStatus.PAUSED, engine.state.value.status)
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
        }

    @Test
    fun aSecondSystemPauseAfterResumingTheSameFetchIsKept() =
        runTest {
            val player = controller()
            source.latency = 5.seconds
            player.playAll(tracks)
            runCurrent()
            engine.pauseRequests.tryEmit(Unit)
            runCurrent()
            player.resume()
            runCurrent()
            assertEquals(PlaybackStatus.LOADING, player.state.value.status)
            engine.pauseRequests.tryEmit(Unit)
            runCurrent()
            settle()

            assertEquals(PlaybackStatus.PAUSED, engine.state.value.status)
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
        }

    @Test
    fun theStatusIsLoadingBeforeTheEngineStops() =
        runTest {
            val player = controller()
            player.playAll(tracks)
            settle()
            emit(PlaybackStatus.PLAYING)
            val seen = mutableListOf<PlaybackStatus>()
            engine.onStop = { seen += player.state.value.status }

            player.next()
            settle()
            emit(PlaybackStatus.PLAYING)
            player.playAll(tracks, 3)
            settle()
            emit(PlaybackStatus.PLAYING)
            source.fail("d", MusicError.STREAM_REFUSED)
            emit(PlaybackStatus.FAILED)

            assertEquals("e", player.currentId)
            assertEquals(List(seen.size) { PlaybackStatus.LOADING }, seen)
        }

    @Test
    fun previousGoesBackAndRestartsTheFirstTrack() =
        runTest {
            val player = controller()
            player.playAll(tracks, 1)
            settle()
            player.previous()
            settle()
            player.previous()
            settle()

            assertEquals(listOf("b", "a", "a"), engine.loads)
        }

    @Test
    fun extendsTheQueueNearTheEndWithoutDuplicates() =
        runTest {
            val player = controller()
            source.related = mapOf("b" to listOf(track("a"), track("x"), track("x"), track("y")))
            player.playAll(listOf(track("a"), track("b")))
            settle()

            assertEquals(listOf("b"), source.relatedRequests)
            assertEquals(
                listOf("a", "b", "x", "y"),
                player.state.value.queue.tracks
                    .map { it.id },
            )
        }

    @Test
    fun endsWhenThereIsNothingRelated() =
        runTest {
            val player = controller()
            player.playAll(listOf(track("a")))
            settle()
            emit(PlaybackStatus.ENDED)

            assertEquals(PlaybackStatus.ENDED, player.state.value.status)
            assertEquals(listOf("a"), engine.loads)
        }

    @Test
    fun nextAndNaturalEndWaitingForRelatedAdvanceOnlyOnce() =
        runTest {
            val player = controller()
            source.related = mapOf("a" to listOf(track("x"), track("y")))
            source.latency = 5.seconds
            player.playAll(listOf(track("a")))
            advanceTimeBy(5.seconds)
            runCurrent()
            // Le flux est chargé ; la suite de la file arrive au même instant.
            player.next()
            engine.emit(PlaybackStatus.ENDED)
            settle()

            assertEquals(listOf("a", "x"), engine.loads)
            assertEquals("x", player.currentId)
        }

    @Test
    fun nextWithNothingRelatedLeavesAPausedTrackPaused() =
        runTest {
            val player = controller()
            player.playAll(listOf(track("a")))
            settle()
            emit(PlaybackStatus.PLAYING)
            player.pause()
            runCurrent()
            player.next()
            settle()
            // Le flux expire ensuite : le rechargement ne doit pas relancer la lecture.
            engine.emit(PlaybackStatus.FAILED, "a")
            settle()

            assertEquals(listOf("a", "a"), engine.loads)
            assertEquals(PlaybackStatus.PAUSED, engine.state.value.status)
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
        }

    @Test
    fun aPauseWhileNextWaitsForRelatedIsKept() =
        runTest {
            val player = controller()
            source.related = mapOf("a" to listOf(track("x")))
            source.latency = 5.seconds
            player.playAll(listOf(track("a")))
            runCurrent()
            player.next()
            runCurrent()
            player.pause()
            settle()

            assertEquals("x", player.currentId)
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
            assertEquals(PlaybackStatus.PAUSED, engine.state.value.status)
        }

    @Test
    fun aPauseAfterTheEndWhileWaitingForRelatedIsKept() =
        runTest {
            val player = controller()
            source.related = mapOf("a" to listOf(track("x")))
            source.latency = 5.seconds
            player.playAll(listOf(track("a")))
            advanceTimeBy(5.seconds)
            runCurrent()
            // Le flux de « a » est chargé, la suite de la file pas encore.
            engine.emit(PlaybackStatus.ENDED)
            runCurrent()
            player.pause()
            runCurrent()
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
            settle()

            assertEquals("x", player.currentId)
            assertEquals(PlaybackStatus.PAUSED, player.state.value.status)
            assertEquals(PlaybackStatus.PAUSED, engine.state.value.status)
        }

    @Test
    fun stopKeepsTheQueueAndIgnoresLaterEvents() =
        runTest {
            val player = controller()
            player.playAll(tracks)
            settle()
            player.stop()
            settle()
            emit(PlaybackStatus.ENDED, "a")

            assertEquals(PlaybackStatus.IDLE, player.state.value.status)
            assertEquals("a", player.currentId)
            assertEquals(listOf("a"), engine.loads)
        }
}
