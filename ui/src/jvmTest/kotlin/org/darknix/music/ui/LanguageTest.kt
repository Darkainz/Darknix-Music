package org.darknix.music.ui

import androidx.compose.ui.text.intl.Locale.Companion.current
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageTest {
    private val before = Locale.getDefault()

    @AfterTest
    fun restore() {
        applyLanguage(AppLanguage.SYSTEM)
        Locale.setDefault(before)
    }

    /** La locale de Compose est celle dont les textes de l'interface sont tirés. */
    @Test
    fun theChosenLanguageReachesComposeAndSystemGivesTheOriginalBack() {
        Locale.setDefault(Locale.GERMANY)

        applyLanguage(AppLanguage.FRENCH)
        assertEquals("fr", current.language)

        applyLanguage(AppLanguage.ENGLISH)
        assertEquals("en", current.language)

        applyLanguage(AppLanguage.SYSTEM)
        assertEquals(Locale.GERMANY, Locale.getDefault())
    }
}
