package org.darknix.music.source

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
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
            .map { compact(it.name.withoutTopic()) }
            .filter(String::isNotEmpty)
            .toSet()
    val title = songTitle(track.title, artists).title
    if (artists.isEmpty() || title.isEmpty()) return emptyList()
    val credits = (track.artists.map { it.name } + track.title).flatMap(::words).toSet()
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
            val newGuest = parsed.guests.any { it !in credits && it !in LINKS }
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

private class SongTitle(
    val title: String,
    val namesArtist: Boolean,
    /** Les mots des invités annoncés (« feat. ... »), retirés du titre. */
    val guests: List<String>,
)

private val TOPIC = Regex("\\s*-\\s*topic\\s*$", RegexOption.IGNORE_CASE)

private fun String.isTopic() = TOPIC.containsMatchIn(this)

private fun String.withoutTopic() = replace(TOPIC, "").trim()

private fun channelName(channel: String) = compact(channel).removeSuffix("vevo").removeSuffix("official")

private val BRACKETS = Regex("[(\\[{【（]([^()\\[\\]{}【】（）]*)[)\\]}】）]")
private val SEPARATORS = Regex("\\s+[-–—]+\\s+|\\s*[|:–—]\\s*|\\s+//\\s+")
private val NOISE =
    setOf(
        "official",
        "officiel",
        "officielle",
        "video",
        "videoclip",
        "vidéo",
        "audio",
        "music",
        "musique",
        "lyric",
        "lyrics",
        "paroles",
        "clip",
        "hd",
        "hq",
        "4k",
        "mv",
        "visualizer",
        "visualiser",
        "remaster",
        "remastered",
    )
private val FEATURING = setOf("feat", "ft", "featuring")
private val LINKS = setOf("and", "et", "x", "with", "avec", "vs")

/** Ces mots annoncent un autre enregistrement : à la suite d'un invité, ils restent dans le titre. */
private val VERSIONS =
    setOf(
        "acapella",
        "acoustic",
        "cover",
        "demo",
        "edit",
        "extended",
        "instrumental",
        "karaoke",
        "live",
        "mix",
        "nightcore",
        "remix",
        "reverb",
        "slowed",
        "sped",
        "version",
    )

private fun isNoise(words: List<String>): Boolean =
    words.any { it in NOISE } && words.all { it in NOISE || it.all(Char::isDigit) }

/**
 * Le titre seul : sans les parenthèses d'habillage ou d'invités, sans les parties qui ne nomment que
 * les artistes. Une autre parenthèse (« live », « remix ») reste dans le titre, comme une partie à part :
 * un « ft. » placé avant elle ne doit pas l'emporter.
 */
private fun songTitle(
    raw: String,
    artists: Set<String>,
): SongTitle {
    val invited = mutableListOf<String>()
    val cleaned =
        BRACKETS.replace(raw) { match ->
            val inside = words(match.groupValues[1])
            val featuring = inside.firstOrNull() in FEATURING && inside.none { it in VERSIONS }
            if (featuring) invited += inside.drop(1)
            val dropped = inside.isEmpty() || isNoise(inside) || featuring
            if (dropped) " " else " | ${match.groupValues[1]} | "
        }
    var namesArtist = false
    val kept = mutableListOf<String>()
    for (segment in cleaned.split(SEPARATORS)) {
        var words = words(segment)
        // Sans parenthèses, rien ne sépare l'invité d'une version : la partie reste alors entière.
        val guests = if (words.any { it in VERSIONS }) -1 else words.indexOfFirst { it in FEATURING }
        val credited = if (guests < 0) words else words.take(guests)
        if (guests >= 0) invited += words.drop(guests + 1).filterNot { it in NOISE }
        if (isArtists(credited, artists)) {
            namesArtist = true
            continue
        }
        if (isNoise(words)) continue
        words = credited
        // Habillage sans parenthèses, en fin de partie : « Titre official video ».
        val tail = words.takeLastWhile { it in NOISE }
        if (tail.any { it == "official" || it == "officiel" || it == "officielle" }) words = words.dropLast(tail.size)
        kept += words
    }
    return SongTitle(kept.joinToString(" "), namesArtist, invited)
}

/** Vrai si ces mots ne sont que des noms d'artistes de la piste, éventuellement reliés (« A & B »). */
private fun isArtists(
    words: List<String>,
    artists: Set<String>,
): Boolean {
    var start = 0
    var found = false
    while (start < words.size) {
        val end = (words.size downTo start + 1).firstOrNull { words.subList(start, it).joinToString("") in artists }
        when {
            end != null -> {
                found = true
                start = end
            }
            words[start] in LINKS -> start++
            else -> return false
        }
    }
    return found
}

private const val ACCENTED = "àáâãäåçèéêëìíîïñòóôõöøùúûüýÿōūāīēẹọṣńǹḿ"
private const val PLAIN = "aaaaaaceeeeiiiinoooooouuuuyyouaieeosnnm"

/** Mots en minuscules et sans accents latins ; l'apostrophe ne coupe pas un mot. */
private fun words(text: String): List<String> {
    val folded = StringBuilder()
    for (char in text.lowercase()) {
        val accent = ACCENTED.indexOf(char)
        when {
            accent >= 0 -> folded.append(PLAIN[accent])
            // Accents décomposés (latin) et apostrophes.
            char in '̀'..'ͯ' || char == '\'' || char == '’' -> Unit
            char == '&' -> folded.append(" and ")
            char.isLetterOrDigit() ||
                char.category == CharCategory.NON_SPACING_MARK ||
                char.category == CharCategory.COMBINING_SPACING_MARK -> folded.append(char)
            else -> folded.append(' ')
        }
    }
    return folded.split(' ').filter(String::isNotEmpty)
}

private fun compact(text: String) = words(text).joinToString("")
