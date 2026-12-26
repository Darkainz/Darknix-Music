package org.darknix.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.darknix.music.source.StreamQuality

/** La langue de l'interface. Sans [tag], celle de l'appareil. */
enum class AppLanguage(
    internal val tag: String?,
) {
    SYSTEM(null),
    ENGLISH("en"),
    FRENCH("fr"),
}

/**
 * Où les réglages sont gardés, à part de la bibliothèque : ils sont lus dès le démarrage, et restent
 * disponibles quand la base ne l'est pas. La lecture et l'écriture ne lèvent pas d'exception.
 */
interface SettingsStore {
    fun get(key: String): String?

    fun set(
        key: String,
        value: String,
    )
}

private const val LANGUAGE = "language"
private const val QUALITY = "quality"
private const val UPDATES = "updateCheck"
private const val UPDATE_CHECKED_AT = "updateCheckedAt"
private const val LATEST_RELEASE = "latestRelease"

/** Les réglages de l'utilisateur. Une seule instance par processus ; lisibles depuis tout fil. */
class Preferences(
    private val store: SettingsStore,
) {
    var language by mutableStateOf(stored(LANGUAGE, AppLanguage.SYSTEM))
        private set

    var quality by mutableStateOf(stored(QUALITY, StreamQuality.HIGH))
        private set

    var checkForUpdates by mutableStateOf(store.get(UPDATES) != false.toString())
        private set

    /** L'étiquette de la dernière version vue : l'avis reste d'un démarrage à l'autre. */
    internal var latestRelease by mutableStateOf(store.get(LATEST_RELEASE)?.ifEmpty { null })
        private set

    /** En millisecondes depuis 1970 ; null avant la première demande. */
    internal val lastUpdateCheck: Long?
        get() = store.get(UPDATE_CHECKED_AT)?.toLongOrNull()

    internal fun chooseUpdateCheck(enabled: Boolean) {
        checkForUpdates = enabled
        store.set(UPDATES, enabled.toString())
    }

    internal fun rememberUpdateCheck(time: Long) = store.set(UPDATE_CHECKED_AT, time.toString())

    internal fun rememberRelease(tag: String?) {
        latestRelease = tag
        store.set(LATEST_RELEASE, tag.orEmpty())
    }

    internal fun chooseLanguage(choice: AppLanguage) {
        language = choice
        store.set(LANGUAGE, choice.name)
    }

    internal fun chooseQuality(choice: StreamQuality) {
        quality = choice
        store.set(QUALITY, choice.name)
    }

    private inline fun <reified T : Enum<T>> stored(
        key: String,
        default: T,
    ): T {
        val name = store.get(key)
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }
}

/** Des réglages qui ne durent que le temps du processus. */
internal class MemorySettingsStore : SettingsStore {
    private val values = mutableMapOf<String, String>()

    override fun get(key: String) = values[key]

    override fun set(
        key: String,
        value: String,
    ) {
        values[key] = value
    }
}
