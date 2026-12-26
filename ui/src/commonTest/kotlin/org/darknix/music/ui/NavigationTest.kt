package org.darknix.music.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.Playlist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationTest {
    @Test
    fun backGoesUpToHomeOnly() =
        runTest {
            val state = AppState(FakeSource(), backgroundScope)
            val home = state.current
            assertFalse(state.back())

            state.openNowPlaying()
            state.openNowPlaying()
            assertTrue(state.back())
            assertSame(home, state.current)
            assertFalse(state.canGoBack)
        }

    @Test
    fun leavingAPageCancelsItsLoading() =
        runTest {
            val cancelled = CompletableDeferred<Unit>()
            val source = FakeSource()
            source.onPlaylist = {
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
            val state = AppState(source, backgroundScope)
            state.open(Playlist("p", "Playlist"))
            runCurrent()
            state.back()
            runCurrent()
            assertTrue(cancelled.isCompleted)
        }

    @Test
    fun anAlbumOpensOnItsPageAndOneWithoutPageDoesNot() =
        runTest {
            var asked: String? = null
            val source = FakeSource()
            source.onAlbum = {
                asked = it
                awaitCancellation()
            }
            val state = AppState(source, backgroundScope)
            state.open(Album(null, "Sans page"))
            assertFalse(state.canGoBack)
            state.open(Album("a", "Album"))
            runCurrent()
            assertEquals("a", asked)
            assertTrue(state.canGoBack)
        }

    @Test
    fun searchFromResultsReplacesThem() =
        runTest {
            val state = AppState(FakeSource(), backgroundScope)
            state.queryText = "a"
            state.search()
            val results = state.current
            state.queryText = "b"
            state.search()
            assertSame(results, state.current)
            assertEquals("b", (results.screen as Screen.Results).search.query)
            state.back()
            assertFalse(state.canGoBack)
        }

    @Test
    fun licencesAreReachedThroughSettingsAndBackStepsOut() =
        runTest {
            val state = AppState(FakeSource(), backgroundScope)
            state.openSettings()
            state.openLicences()
            val component = components.first()
            state.openLicence(component)
            assertSame(component, (state.current.screen as Screen.LicenceText).component)
            assertTrue(state.back())
            assertIs<Screen.Licences>(state.current.screen)
            assertTrue(state.back())
            assertIs<Screen.Settings>(state.current.screen)
            assertTrue(state.back())
            assertFalse(state.canGoBack)
        }

    @Test
    fun focusIsRestoredToTheLastChoice() {
        val memory = FocusMemory()
        assertTrue(memory.wants("first", isDefault = true))
        memory.focused("third")
        assertFalse(memory.wants("third", isDefault = false))
        memory.arm()
        assertFalse(memory.wants("first", isDefault = true))
        assertTrue(memory.wants("third", isDefault = false))
        memory.reset()
        assertTrue(memory.wants("first", isDefault = true))
    }
}
