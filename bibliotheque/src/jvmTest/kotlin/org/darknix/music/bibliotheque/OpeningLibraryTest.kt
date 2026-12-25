package org.darknix.music.bibliotheque

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class OpeningLibraryTest {
    private fun settled(open: () -> Library?) =
        runBlocking { openingLibrary(open).first { it != LibraryState.Opening } }

    @Test
    fun aNewerDatabaseIsReportedAsSuch() {
        assertEquals(LibraryState.Unavailable(newer = true), settled { null })
    }

    @Test
    fun aFailureToOpenDoesNotEscape() {
        assertEquals(LibraryState.Unavailable(newer = false), settled { throw IOException("x") })
    }
}
