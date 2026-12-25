package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.darknix.music.bibliotheque.LibraryState
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryScreensTest {
    private val library = FakeLibrary()
    private val track = tracks("1").single()

    private fun TestScope.app(state: LibraryState = LibraryState.Ready(library)) =
        AppState(FakeSource(), backgroundScope, MutableStateFlow(state))

    private fun <T> LibraryList<T>.values() = (this as LibraryList.Items).values

    private fun TestScope.playlists(state: AppState): List<Playlist> {
        runCurrent()
        return (state.current.screen as Screen.Playlists).playlists.value.values()
    }

    @Test
    fun aFavoriteIsListedAndCanBeRemoved() =
        runTest {
            val state = app()
            state.setFavorite(track, true)
            state.openFavorites()
            runCurrent()
            val screen = assertIs<Screen.Favorites>(state.current.screen)
            assertEquals(listOf(track), screen.tracks.value.values())
            assertEquals(setOf("1"), state.favoriteIds().first())
            state.setFavorite(track, false)
            runCurrent()
            assertEquals(emptyList<Track>(), screen.tracks.value.values())
        }

    @Test
    fun theTrackChosenWhenOpeningIsTheOneAdded() =
        runTest {
            val state = app()
            state.openNowPlaying()
            val nowPlaying = state.current
            state.openPlaylists(adding = track)
            (state.current.screen as Screen.Playlists).name.edit { append("  Mix  ") }
            state.createPlaylist()
            runCurrent()
            assertEquals(nowPlaying, state.current)
            state.openPlaylists(adding = tracks("2").single())
            val mix = playlists(state).single()
            assertEquals("Mix", mix.title)
            state.addTo(mix)
            runCurrent()
            assertEquals(tracks("1", "2"), library.playlistTracks(mix.id).first())
            assertEquals(nowPlaying, state.current)
        }

    @Test
    fun aBlankNameCreatesNothing() =
        runTest {
            val state = app()
            state.openPlaylists()
            (state.current.screen as Screen.Playlists).name.edit { append("   ") }
            state.createPlaylist()
            assertEquals(emptyList(), playlists(state))
        }

    @Test
    fun deletingAPlaylistAsksFirstThenLeavesItsScreen() =
        runTest {
            val state = app()
            val mix = library.createPlaylist("Mix")
            state.openPlaylists()
            val list = state.current
            state.open(mix, local = true)
            state.askToDelete(mix)
            state.back()
            runCurrent()
            assertEquals(listOf(mix), library.playlists.first())
            state.askToDelete(mix)
            state.confirmDeletion()
            assertEquals(list, state.current)
            assertEquals(emptyList(), playlists(state))
        }

    @Test
    fun clearingTheHistoryAsksFirst() =
        runTest {
            val state = app()
            library.addToHistory(track)
            state.openRecents()
            val recents = assertIs<Screen.Recents>(state.current.screen)
            state.askToClearHistory()
            runCurrent()
            assertEquals(listOf(track), library.history.first())
            state.confirmHistoryClearing()
            runCurrent()
            assertEquals(recents, state.current.screen)
            assertEquals(emptyList<Track>(), recents.tracks.value.values())
        }

    @Test
    fun aFailedWriteIsReportedAndForgottenOnTheNextScreen() =
        runTest {
            val state = app()
            library.broken = true
            state.setFavorite(track, true)
            runCurrent()
            assertTrue(state.writeFailed)
            state.openFavorites()
            assertFalse(state.writeFailed)
        }

    @Test
    fun aLibraryThatCannotBeUsedIsSaidSo() =
        runTest {
            val state = app(LibraryState.Unavailable(newer = true))
            state.openFavorites()
            runCurrent()
            val screen = assertIs<Screen.Favorites>(state.current.screen)
            assertEquals(LibraryList.Failed(LibraryFailure.NEWER), screen.tracks.value)
            assertNull(state.favoriteIds().first())
        }

    private fun chosen(
        key: String,
        vararg ids: String,
    ) = FocusMemory().apply {
        follow(ids.toList())
        focused(key)
    }

    @Test
    fun afterARemovalTheNeighbourTakesTheFocus() {
        val memory = chosen(REMOVE + "b", "a", "b", "c")
        memory.follow(listOf("a", "c"))
        assertTrue(memory.wants(ROW + "c", isDefault = false))

        val last = chosen(ROW + "c", "a", "b", "c")
        last.follow(listOf("a", "b"))
        assertTrue(last.wants(ROW + "b", isDefault = false))
    }

    @Test
    fun anEmptiedListGivesTheFocusBack() {
        val memory = chosen(ROW + "a", "a")
        memory.follow(emptyList())
        assertNull(memory.saved)
        assertTrue(memory.armed)
    }

    @Test
    fun theFocusFollowsARowThatMoves() {
        val memory = chosen(ROW + "c", "a", "b", "c")
        memory.follow(listOf("c", "a", "b"))
        assertTrue(memory.wants(ROW + "c", isDefault = false))
        assertEquals(0, memory.awaitedRow(listOf("c", "a", "b")))
    }

    @Test
    fun aListThatChangesElsewhereLeavesTheFocusAlone() {
        val memory = chosen("playAll", "a", "b")
        memory.follow(listOf("b"))
        assertFalse(memory.armed)
    }
}
