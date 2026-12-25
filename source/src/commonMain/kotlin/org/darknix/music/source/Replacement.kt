package org.darknix.music.source

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.NAME_LINKS
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import org.darknix.music.domaine.channelName
import org.darknix.music.domaine.compactName
import org.darknix.music.domaine.isTopic
import org.darknix.music.domaine.nameWords
import org.darknix.music.domaine.songTitle
import org.darknix.music.domaine.withoutTopic
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// Repli quand la source refuse un titre (chaînes « Artiste - Topic » dans certaines régions) : la même
// chanson en vidéo ordinaire. Mieux vaut ne rien jouer que jouer une autre chanson.

private const val MAX_CANDIDATES = 3

/** Un clip ajoute souvent quelques secondes au titre seul. */
private val TOLERANCE = 7.seconds

/** Un invité que la piste n'annonce pas peut signaler un remix : la durée doit alors presque coïncider. */
private val GUEST_TOLERANCE = 2.seconds

/**
 * Le flux de [track], sinon celui d'une vidéo équivalente. File, titre et pochette restent ceux de [track].
 * YouTube refuse par moments une vidéo ordinaire qu'il sert à la demande suivante : elle est redemandée une
 * fois. Les envois « Topic », refusés pour de bon, ne le sont pas.
 * Sans équivalent sûr, le refus est rendu tel quel ; seule l'absence de réseau le remplace.
 */
internal suspend fun streamWithFallback(
    track: Track,
    extract: suspend (String) -> Outcome<StreamInfo>,
    search: suspend (String) -> Outcome<List<Track>>,
    diagnostics: Diagnostics = Diagnostics.NONE,
): Outcome<StreamInfo> {
    val refusal = Outcome.Failure(MusicError.STREAM_REFUSED)
    var refused = extract(track.id)
    if (refused == refusal && track.artists.none { it.name.isTopic() }) {
        currentCoroutineContext().ensureActive()
        diagnostics.log(DiagnosticStep.RETRY, track.id, reason = "refused_asked_again")
        refused = extract(track.id)
    }
    if (refused != refusal) return refused
    val artist =
        track.artists
            .firstOrNull()
            ?.name
            ?.withoutTopic() ?: return refused
    currentCoroutineContext().ensureActive()
    val searching = TimeSource.Monotonic.markNow()
    diagnostics.log(DiagnosticStep.SEARCH, track.id, reason = "start")
    val found =
        when (val result = search("$artist ${track.title}")) {
            is Outcome.Success -> result.value

            is Outcome.Failure -> {
                diagnostics.log(DiagnosticStep.SEARCH, track.id, result.error.name, elapsed = searching.elapsedNow())
                return if (result.error == MusicError.NO_NETWORK) result else refused
            }
        }
    val candidates = replacements(track, found).take(MAX_CANDIDATES)
    diagnostics.log(
        DiagnosticStep.SEARCH,
        track.id,
        reason = "candidates+${candidates.size}",
        elapsed = searching.elapsedNow(),
    )
    for (candidate in candidates) {
        currentCoroutineContext().ensureActive()
        val trying = TimeSource.Monotonic.markNow()
        val stream = extract(candidate.id)
        diagnostics.log(
            DiagnosticStep.CANDIDATE,
            track.id,
            reason = if (stream is Outcome.Failure) stream.error.name else "success",
            candidate = candidate.id,
            elapsed = trying.elapsedNow(),
        )
        if (stream is Outcome.Success) return stream
        if (stream == Outcome.Failure(MusicError.NO_NETWORK)) return stream
    }
    return refused
}

/**
 * Les vidéos qui sont à coup sûr la chanson de [track] : même titre une fois ôtés les mots d'habillage
 * (« official video »...), même artiste, durée proche. Tout mot en plus (live, remix, cover) les écarte.
 * Les meilleures d'abord : sans invité inattendu, puis chaîne de l'artiste, puis durée la plus proche.
 */
internal fun replacements(
    track: Track,
    found: List<Track>,
): List<Track> {
    val artists =
        track.artists
            .map { compactName(it.name.withoutTopic()) }
            .filter(String::isNotEmpty)
            .toSet()
    val title = songTitle(track.title, artists).title
    if (artists.isEmpty() || title.isEmpty()) return emptyList()
    val credits = (track.artists.map { it.name } + track.title).flatMap(::nameWords).toSet()
    return found
        .mapNotNull { candidate ->
            val channel =
                candidate.artists
                    .firstOrNull()
                    ?.name
                    .orEmpty()
            if (candidate.id == track.id || channel.isTopic()) return@mapNotNull null
            val parsed = songTitle(candidate.title, artists)
            if (parsed.title != title) return@mapNotNull null
            val ownChannel = channelName(channel) in artists
            if (!ownChannel && !parsed.namesArtist) return@mapNotNull null
            val gap = gap(track.duration, candidate.duration)
            val newGuest = parsed.guests.any { it !in credits && it !in NAME_LINKS }
            val allowed = if (newGuest) GUEST_TOLERANCE else TOLERANCE
            // Sans durée connue, seule la chaîne de l'artiste, sans invité inattendu, est assez sûre.
            if (if (gap == null) !ownChannel || newGuest else gap > allowed) return@mapNotNull null
            Ranked(candidate, newGuest, ownChannel, gap ?: Duration.ZERO)
        }.sortedWith(
            compareBy<Ranked> { it.newGuest }.thenByDescending { it.ownChannel }.thenBy { it.gap },
        ).map { it.track }
}

private class Ranked(
    val track: Track,
    val newGuest: Boolean,
    val ownChannel: Boolean,
    val gap: Duration,
)

private fun gap(
    wanted: Duration?,
    got: Duration?,
): Duration? = if (wanted == null || got == null) null else abs((wanted - got).inWholeSeconds).seconds
