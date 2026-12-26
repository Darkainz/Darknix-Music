package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.darknix.music.bibliotheque.LibraryState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Les rubriques du menu latéral de la télé, et la file d'« En cours ». */
@OptIn(ExperimentalCoroutinesApi::class)
class TvNavigationTest {
    private fun TestScope.app() =
        AppState(FakeSource(), backgroundScope, MutableStateFlow(LibraryState.Ready(FakeLibrary())))

    @Test
    fun aSectionReplacesTheStackSoThatBackGoesHomeThenLeaves() =
        runTest {
            val state = app()
            val home = state.current
            state.openSection(Section.FAVORITES)
            state.openSection(Section.RECENTS)
            state.openSection(Section.PLAYLISTS)
            assertIs<Screen.Playlists>(state.current.screen)
            assertEquals(Section.PLAYLISTS, state.section)
            assertTrue(state.back())
            assertSame(home, state.current)
            assertFalse(state.back())
        }

    @Test
    fun theSearchSectionReturnsHomeAndGivesTheFieldItsFocusBack() =
        runTest {
            val state = app()
            val home = state.current
            state.openSection(Section.FAVORITES)
            state.openSection(Section.SEARCH)
            assertSame(home, state.current)
            assertFalse(state.canGoBack)

            home.focus.focused("favorites")
            state.openSection(Section.SEARCH)
            assertTrue(home.focus.wants("search", isDefault = true))
        }

    @Test
    fun choosingTheOpenSectionKeepsItsScreen() =
        runTest {
            val state = app()
            state.openSection(Section.FAVORITES)
            val favorites = state.current
            state.openSection(Section.FAVORITES)
            assertSame(favorites, state.current)

            state.openNowPlaying()
            state.openSection(Section.FAVORITES)
            assertSame(favorites, state.current)
        }

    @Test
    fun thePlaylistPickerIsNotTheRootOfItsSection() =
        runTest {
            val state = app()
            state.openPlaylists(adding = tracks("1").single())
            state.openSection(Section.PLAYLISTS)
            runCurrent()
            assertEquals(null, (state.current.screen as Screen.Playlists).adding)
            state.back()
            assertFalse(state.canGoBack)
        }

    @Test
    fun theSectionFollowsTheScreensOpenedFromHome() =
        runTest {
            val state = app()
            assertEquals(Section.SEARCH, state.section)
            state.queryText = "a"
            state.search()
            assertEquals(Section.SEARCH, state.section)
            state.openRecents()
            assertEquals(Section.RECENTS, state.section)
        }

    @Test
    fun theSettingsSectionKeepsItsScreenAndCoversTheLicences() =
        runTest {
            val state = app()
            state.openSection(Section.SETTINGS)
            val settings = state.current
            assertIs<Screen.Settings>(settings.screen)

            state.openLicences()
            assertEquals(Section.SETTINGS, state.section)
            state.openLicence(components.first())
            assertEquals(Section.SETTINGS, state.section)

            state.openSection(Section.SETTINGS)
            assertSame(settings, state.current)
            state.back()
            assertFalse(state.canGoBack)
        }

    @Test
    fun theQueueOpensOnTheCurrentTrackUnlessARowAwaitsTheFocus() {
        assertEquals(7, queueStartIndex(savedFocus = null, currentIndex = 7))
        assertEquals(7, queueStartIndex(savedFocus = "playPause", currentIndex = 7))
        assertEquals(2, queueStartIndex(savedFocus = "queue:2", currentIndex = 7))
        assertEquals(0, queueStartIndex(savedFocus = null, currentIndex = -1))
    }
}
