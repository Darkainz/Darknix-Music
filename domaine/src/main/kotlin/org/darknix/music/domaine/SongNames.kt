package org.darknix.music.domaine

// Nettoyage des noms de titres et de chaînes, pour reconnaître une même chanson sous ses habillages.

private val TOPIC = Regex("\\s*-\\s*topic\\s*$", RegexOption.IGNORE_CASE)

/** Vrai pour une chaîne « Artiste - Topic ». */
fun String.isTopic() = TOPIC.containsMatchIn(this)

fun String.withoutTopic() = replace(TOPIC, "").trim()

/** Le nom d'une chaîne en un seul mot, sans « VEVO » ni « Official » à la fin. */
fun channelName(channel: String) = compactName(channel).removeSuffix("vevo").removeSuffix("official")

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

/** Les mots qui relient des noms d'artistes. */
val NAME_LINKS = setOf("and", "et", "x", "with", "avec", "vs")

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

class SongTitle(
    val title: String,
    val namesArtist: Boolean,
    /** Les mots des invités annoncés (« feat. ... »), retirés du titre. */
    val guests: List<String>,
)

/** Les deux côtés du premier séparateur (« Artiste - Titre »), ou le titre entier s'il n'y en a pas. */
fun titleParts(raw: String): List<String> = raw.split(SEPARATORS, limit = 2)

/**
 * Le titre seul : sans les parenthèses d'habillage ou d'invités, sans les parties qui ne nomment que
 * les artistes ([artists] : leurs noms passés par [compactName]). Une autre parenthèse (« live », « remix »)
 * reste dans le titre, comme une partie à part : un « ft. » placé avant elle ne doit pas l'emporter.
 */
fun songTitle(
    raw: String,
    artists: Set<String>,
): SongTitle {
    val invited = mutableListOf<String>()
    val cleaned =
        BRACKETS.replace(raw) { match ->
            val inside = nameWords(match.groupValues[1])
            val featuring = inside.firstOrNull() in FEATURING && inside.none { it in VERSIONS }
            if (featuring) invited += inside.drop(1)
            val dropped = inside.isEmpty() || isNoise(inside) || featuring
            if (dropped) " " else " | ${match.groupValues[1]} | "
        }
    var namesArtist = false
    val kept = mutableListOf<String>()
    for (segment in cleaned.split(SEPARATORS)) {
        var words = nameWords(segment)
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
            words[start] in NAME_LINKS -> start++
            else -> return false
        }
    }
    return found
}

private const val ACCENTED = "àáâãäåçèéêëìíîïñòóôõöøùúûüýÿōūāīēẹọṣńǹḿ"
private const val PLAIN = "aaaaaaceeeeiiiinoooooouuuuyyouaieeosnnm"

/** Mots en minuscules et sans accents latins ; l'apostrophe ne coupe pas un mot. */
fun nameWords(text: String): List<String> {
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

fun compactName(text: String) = nameWords(text).joinToString("")
