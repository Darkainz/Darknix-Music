package org.darknix.music.ui

import org.darknix.music.source.StreamQuality
import kotlin.test.Test
import kotlin.test.assertEquals

internal class MapStore(
    val values: MutableMap<String, String> = mutableMapOf(),
) : SettingsStore {
    override fun get(key: String) = values[key]

    override fun set(
        key: String,
        value: String,
    ) {
        values[key] = value
    }
}

class PreferencesTest {
    @Test
    fun nothingStoredMeansTheSystemLanguageAndHighQuality() {
        val preferences = Preferences(MapStore())

        assertEquals(AppLanguage.SYSTEM, preferences.language)
        assertEquals(StreamQuality.HIGH, preferences.quality)
    }

    @Test
    fun choicesAreFoundAgainAfterARestart() {
        val store = MapStore()
        Preferences(store).apply {
            chooseLanguage(AppLanguage.FRENCH)
            chooseQuality(StreamQuality.LOW)
        }

        val restarted = Preferences(store)

        assertEquals(AppLanguage.FRENCH, restarted.language)
        assertEquals(StreamQuality.LOW, restarted.quality)
    }

    @Test
    fun anUnknownStoredValueFallsBackToTheDefault() {
        val preferences = Preferences(MapStore(mutableMapOf("language" to "KLINGON", "quality" to "")))

        assertEquals(AppLanguage.SYSTEM, preferences.language)
        assertEquals(StreamQuality.HIGH, preferences.quality)
    }
}
