package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/** La saisie depuis un téléphone sur l'écran de recherche de la télé. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneEntryTest {
    private class FakeSession(
        val onText: (String) -> Unit,
    ) : PhoneSession {
        var isClosed = false
        override val address = "page"
        override val qrSize = 1

        override fun isDark(
            x: Int,
            y: Int,
        ) = true

        override fun close() {
            isClosed = true
        }
    }

    private class FakeKeyboard : PhoneKeyboard {
        var hasNetwork = true
        val sessions = mutableListOf<FakeSession>()

        override suspend fun open(
            texts: PhoneTexts,
            onText: (String) -> Unit,
        ): PhoneSession? = if (hasNetwork) FakeSession(onText).also { sessions.add(it) } else null
    }

    private val keyboard = FakeKeyboard()
    private val texts = PhoneTexts("en", "title", "label", "send", "sent", "refused")

    private fun TestScope.app() = AppState(FakeSource(), backgroundScope, phoneKeyboard = keyboard)

    private fun TestScope.shown(): AppState {
        val state = app()
        state.setForeground(true)
        state.phone.show(texts)
        runCurrent()
        return state
    }

    @Test
    fun aReceivedTextStartsASearchAndClosesThePage() =
        runTest {
            val state = shown()
            keyboard.sessions.single().onText("daft punk")
            runCurrent()

            val results = assertIs<Screen.Results>(state.current.screen)
            assertEquals("daft punk", results.search.query)
            assertEquals("daft punk", state.queryText)
            assertTrue(keyboard.sessions.single().isClosed)
        }

    @Test
    fun comingBackToTheScreenOpensAPageWithANewCode() =
        runTest {
            val state = shown()
            keyboard.sessions.single().onText("a")
            runCurrent()
            state.phone.hide()
            state.back()
            state.phone.show(texts)
            runCurrent()

            assertEquals(2, keyboard.sessions.size)
            assertFalse(keyboard.sessions.last().isClosed)
        }

    @Test
    fun aTextThatLeavesTheScreenThereGetsANewPage() =
        runTest {
            val state = shown()
            keyboard.sessions.single().onText("   ")
            runCurrent()

            assertFalse(state.canGoBack)
            assertEquals(2, keyboard.sessions.size)
            assertNotSame(keyboard.sessions.first(), keyboard.sessions.last())
            assertTrue(keyboard.sessions.first().isClosed)
            assertFalse(keyboard.sessions.last().isClosed)
        }

    @Test
    fun leavingTheScreenClosesThePageAndIgnoresALateText() =
        runTest {
            val state = shown()
            state.phone.hide()

            assertTrue(keyboard.sessions.single().isClosed)
            keyboard.sessions.single().onText("late")
            runCurrent()
            assertFalse(state.canGoBack)
            assertEquals("", state.queryText)
        }

    @Test
    fun goingToTheBackgroundClosesThePageAtOnceAndComingBackReopensIt() =
        runTest {
            val state = shown()
            // Le texte est arrivé mais pas encore traité.
            keyboard.sessions.single().onText("late")
            state.setForeground(false)

            assertTrue(keyboard.sessions.single().isClosed)
            runCurrent()
            assertFalse(state.canGoBack)
            assertEquals(1, keyboard.sessions.size)

            state.setForeground(true)
            runCurrent()
            assertEquals(2, keyboard.sessions.size)
            assertFalse(keyboard.sessions.last().isClosed)
        }

    @Test
    fun aTextArrivingJustAfterAnotherScreenOpenedIsIgnored() =
        runTest {
            val state = shown()
            state.openFavorites()
            keyboard.sessions.single().onText("late")
            runCurrent()

            assertIs<Screen.Favorites>(state.current.screen)
            assertEquals("", state.queryText)
        }

    @Test
    fun nothingOpensWhileTheScreenIsHiddenOrTheAppIsInTheBackground() =
        runTest {
            val state = app()
            state.phone.show(texts)
            runCurrent()
            state.phone.hide()
            state.setForeground(true)
            runCurrent()

            assertTrue(keyboard.sessions.isEmpty())
        }

    @Test
    fun withoutALocalNetworkThePanelSaysSoAndTriesAgain() =
        runTest {
            keyboard.hasNetwork = false
            val state = shown()
            assertEquals(PhonePanel.NoNetwork, state.phone.panel)

            keyboard.hasNetwork = true
            advanceTimeBy(10_000)
            runCurrent()
            assertIs<PhonePanel.Open>(state.phone.panel)
        }
}
