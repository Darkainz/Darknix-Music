package org.darknix.music.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.darknix.music.domaine.APP_VERSION
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PROJECT_URL
import org.darknix.music.source.ReleaseSource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** La page à ouvrir pour une nouvelle version : écrite ici, et non reprise de la réponse de GitHub. */
internal const val LATEST_RELEASE_URL = "$PROJECT_URL/releases/latest"

/**
 * L'avis de nouvelle version : une demande par jour au plus, désactivable. Rien n'est téléchargé ni
 * installé, et sans réponse rien n'est dit. [scope] et les appels sont confinés au fil principal.
 */
internal class UpdateCheck(
    private val releases: ReleaseSource,
    private val preferences: Preferences,
    private val scope: CoroutineScope,
    private val current: String = APP_VERSION,
    /** L'heure, en millisecondes depuis 1970. */
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private var job: Job? = null

    /** La version à annoncer ; null s'il n'y en a pas, ou si l'avis est désactivé. */
    val newVersion: String?
        get() =
            preferences.latestRelease
                ?.takeIf { preferences.checkForUpdates }
                ?.let { newerVersion(it, current) }

    /** Demande la dernière version si le jour est passé. */
    fun run() {
        if (!preferences.checkForUpdates || job?.isActive == true) return
        val time = now()
        val last = preferences.lastUpdateCheck
        // Une date à venir vient d'une horloge remise en arrière : elle ne bloque rien.
        if (last != null && time - last in 0 until INTERVAL) return
        // Notée avant la réponse : un échec compte aussi, pour ne pas insister.
        preferences.rememberUpdateCheck(time)
        job =
            scope.launch {
                val latest = releases.latestTag()
                if (latest is Outcome.Success) preferences.rememberRelease(latest.value)
            }
    }

    fun enable(enabled: Boolean) {
        preferences.chooseUpdateCheck(enabled)
        if (enabled) run()
    }
}

/** La version que porte [tag] (« v1.2.0 »), si elle dépasse [current] ; null sinon ou si elle est illisible. */
internal fun newerVersion(
    tag: String,
    current: String,
): String? {
    val version = tag.removePrefix("v").removePrefix("V")
    val latest = numbers(version) ?: return null
    val running = numbers(current) ?: return null
    for (place in 0 until maxOf(latest.size, running.size)) {
        val difference = latest.getOrElse(place) { 0 }.compareTo(running.getOrElse(place) { 0 })
        if (difference != 0) return version.takeIf { difference > 0 }
    }
    return null
}

/** « 1.2.0-rc1 » donne 1, 2, 0 ; null si ce n'est pas une suite de nombres. */
private fun numbers(version: String): List<Int>? {
    val parts = version.substringBefore('-').substringBefore('+').split('.')
    return parts.map { it.toIntOrNull() ?: return null }
}

private val INTERVAL = 1.days.inWholeMilliseconds
