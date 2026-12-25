package org.darknix.music.paroles

import org.darknix.music.domaine.Track
import org.darknix.music.domaine.channelName
import org.darknix.music.domaine.compactName
import org.darknix.music.domaine.isTopic
import org.darknix.music.domaine.nameWords
import org.darknix.music.domaine.songTitle
import org.darknix.music.domaine.titleParts
import org.darknix.music.domaine.withoutTopic
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.DurationUnit

/** Écart de durée admis : au-delà, les horodatages ne colleraient pas. */
private const val TOLERANCE_SECONDS = 2.0

private val SECONDS_ACCEPTED = 1..3600
private val CHANNEL_SUFFIX = Regex("\\s*(vevo|official)\\s*$", RegexOption.IGNORE_CASE)
private val CREDITS = Regex("[,;&/]|\\s(feat|ft|x)\\.?\\s", RegexOption.IGNORE_CASE)

/** Une façon de nommer la chanson auprès de LRCLIB. */
internal data class LyricsQuery(
    val artist: String,
    val title: String,
    val album: String?,
    /** La durée jouée, en secondes. */
    val duration: Double,
) {
    val durationSeconds: Int get() = duration.roundToInt()

    private val artists = setOf(compactName(artist), channelName(artist)) - ""

    fun fitsDuration(seconds: Double) = abs(seconds - duration) <= TOLERANCE_SECONDS

    fun isSameSong(
        foundTitle: String,
        foundArtist: String,
    ): Boolean {
        val credited = listOf(foundArtist, foundArtist.split(CREDITS).first())
        return credited.any { compactName(it) in artists } && comparable(foundTitle) == comparable(title)
    }

    private fun comparable(raw: String) = cleanTitle(raw, artists)
}

/** Un morceau qui porte le nom de l'artiste serait sinon entièrement effacé. */
private fun cleanTitle(
    raw: String,
    artists: Set<String>,
): String = songTitle(raw, artists).title.ifEmpty { nameWords(raw).joinToString(" ") }

/** Le titre tel qu'il est s'il n'y a rien à nettoyer : la version nettoyée perd « & » et la ponctuation. */
private fun queryTitle(
    raw: String,
    artists: Set<String>,
): String {
    val cleaned = cleanTitle(raw, artists)
    return if (cleaned == nameWords(raw).joinToString(" ")) raw.trim() else cleaned
}

/**
 * Les noms à essayer, le plus probable d'abord. Vide sans artiste, sans titre ou sans durée : rien ne
 * permettrait de vérifier que les paroles trouvées sont les bonnes.
 */
internal fun lyricsQueries(track: Track): List<LyricsQuery> {
    val first = track.artists.firstOrNull() ?: return emptyList()
    val duration = track.duration?.toDouble(DurationUnit.SECONDS) ?: return emptyList()
    if (duration.roundToInt() !in SECONDS_ACCEPTED) return emptyList()
    val album = track.album?.title?.takeIf(String::isNotBlank)
    val channel = first.name.withoutTopic()
    val known =
        track.artists
            .flatMap { listOf(compactName(it.name.withoutTopic()), channelName(it.name.withoutTopic())) }
            .filter(String::isNotEmpty)
            .toSet()
    val queries = mutableListOf<LyricsQuery>()
    // Vidéo ordinaire d'une chaîne que le titre ne nomme pas (une maison de disques) : « Artiste - Titre ».
    if (first.id == null && !first.name.isTopic() && !songTitle(track.title, known).namesArtist) {
        val parts = titleParts(track.title)
        if (parts.size == 2) {
            val (artist, rest) = parts.map(String::trim)
            val artists = setOf(compactName(artist))
            if (compactName(artist).isNotEmpty() && songTitle(rest, artists).title.isNotEmpty()) {
                queries += LyricsQuery(artist, queryTitle(rest, artists), album, duration)
            }
        }
    }
    val artist = channel.replace(CHANNEL_SUFFIX, "").ifBlank { channel }
    val title = queryTitle(track.title, known)
    if (artist.isNotBlank() && title.isNotBlank()) queries += LyricsQuery(artist, title, album, duration)
    return queries
}
