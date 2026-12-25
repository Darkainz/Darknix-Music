package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.darknix.music.bibliotheque.LibraryState
import org.darknix.music.domaine.PlayQueue
import org.darknix.music.lecteur.PlaybackState
import org.darknix.music.lecteur.PlaybackStatus
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryTest {
    private val library = FakeLibrary()
    private val opened = MutableStateFlow<LibraryState>(LibraryState.Ready(library))
    private val playback = MutableStateFlow(PlaybackState())
    private val queue = tracks("1", "2")

    private fun TestScope.record() {
        backgroundScope.launch { recordHistory(playback, opened) }
        runCurrent()
    }

    private fun TestScope.emit(
        index: Int,
        status: PlaybackStatus,
    ) {
        playback.value = PlaybackState(PlayQueue(queue, index), status)
        runCurrent()
    }

    @Test
    fun aTrackIsRecordedOncePlayingAndNotAgainAfterAPause() =
        runTest {
            record()
            emit(0, PlaybackStatus.LOADING)
            assertEquals(emptyList(), library.added)
            emit(0, PlaybackStatus.PLAYING)
            emit(0, PlaybackStatus.PAUSED)
            emit(0, PlaybackStatus.PLAYING)
            assertEquals(listOf("1"), library.added)
        }

    @Test
    fun aFailedTrackIsNotRecorded() =
        runTest {
            record()
            emit(0, PlaybackStatus.LOADING)
            emit(0, PlaybackStatus.FAILED)
            emit(1, PlaybackStatus.LOADING)
            emit(1, PlaybackStatus.PLAYING)
            assertEquals(listOf("2"), library.added)
        }

    @Test
    fun theSameTrackPlayedAgainIsRecordedAgain() =
        runTest {
            record()
            emit(0, PlaybackStatus.PLAYING)
            emit(0, PlaybackStatus.ENDED)
            emit(0, PlaybackStatus.PLAYING)
            assertEquals(listOf("1", "1"), library.added)
        }

    @Test
    fun aTrackStartedWhileTheLibraryOpensIsKept() =
        runTest {
            opened.value = LibraryState.Opening
            record()
            emit(0, PlaybackStatus.PLAYING)
            opened.value = LibraryState.Ready(library)
            runCurrent()
            assertEquals(listOf("1"), library.added)
        }

    @Test
    fun aFailedWriteDoesNotStopTheRecording() =
        runTest {
            record()
            library.broken = true
            emit(0, PlaybackStatus.PLAYING)
            library.broken = false
            emit(1, PlaybackStatus.PLAYING)
            assertEquals(listOf("2"), library.added)
        }
}
