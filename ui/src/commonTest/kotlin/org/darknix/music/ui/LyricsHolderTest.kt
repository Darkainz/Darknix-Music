package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.LyricLine
import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.Track
import org.darknix.music.paroles.LyricsProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsHolderTest {
    private val lyrics = Lyrics(listOf(LyricLine(1.seconds, "a"), LyricLine(5.seconds, "b")))
    private var answer: Outcome<Lyrics?> = Outcome.Success(lyrics)
    private val asked = mutableListOf<Duration?>()

    private val provider =
        object : LyricsProvider {
            override suspend fun find(track: Track): Outcome<Lyrics?> {
                asked += track.duration
                return answer
            }
        }

    private fun TestScope.holder() = LyricsHolder(provider, this)

    private fun track(seconds: Int) = tracks("1").single().copy(duration = seconds.seconds)

    @Test
    fun aDurationCorrectedRightAfterTheStartIsTheOnlyOneSent() =
        runTest {
            val holder = holder()
            holder.show(track(180))
            holder.show(track(200))
            advanceUntilIdle()
            assertEquals(listOf<Duration?>(200.seconds), asked)
            assertEquals(LoadState.Content(lyrics), holder.state)
        }

    @Test
    fun theSameTrackIsNotAskedAgain() =
        runTest {
            val holder = holder()
            holder.show(track(200))
            advanceUntilIdle()
            holder.show(track(201))
            advanceUntilIdle()
            assertEquals(1, asked.size)
        }

    @Test
    fun closingBeforeTheRequestSendsNothing() =
        runTest {
            val holder = holder()
            holder.show(track(200))
            holder.stop()
            advanceUntilIdle()
            assertEquals(emptyList<Duration?>(), asked)
            holder.show(track(200))
            advanceUntilIdle()
            assertEquals(LoadState.Content(lyrics), holder.state)
        }

    @Test
    fun noLyricsIsNotAFailureAndAFailureCanBeRetried() =
        runTest {
            val holder = holder()
            answer = Outcome.Failure(MusicError.NO_NETWORK)
            holder.show(track(200))
            advanceUntilIdle()
            assertEquals(LoadState.Error(MusicError.NO_NETWORK), holder.state)
            answer = Outcome.Success(null)
            holder.retry()
            advanceUntilIdle()
            assertEquals(LoadState.Empty, holder.state)
        }

    @Test
    fun theLineFollowsThePositionBothWays() {
        assertEquals(-1, lyrics.lineAt(Duration.ZERO))
        assertEquals(0, lyrics.lineAt(1.seconds))
        assertEquals(1, lyrics.lineAt(60.seconds))
        assertEquals(0, lyrics.lineAt(4.seconds))
    }
}
