package org.darknix.music.paroles

import org.darknix.music.domaine.LyricLine
import org.darknix.music.domaine.Lyrics
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val STAMP = Regex("\\s*\\[(\\d{1,3}):([0-5]?\\d)(?:[.:](\\d{1,3}))?]")
private val WORD_STAMP = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")
private val OFFSET = Regex("\\[offset:\\s*([+-]?\\d{1,7})\\s*]", RegexOption.IGNORE_CASE)

/**
 * Paroles au format LRC : « [mm:ss.cc] texte », plusieurs horodatages possibles par ligne. Une ligne sans
 * horodatage lisible est ignorée. Les lignes vides marquent les silences. Null sans aucun texte horodaté.
 */
internal fun parseLrc(text: String): Lyrics? {
    var offset = Duration.ZERO
    val lines = mutableListOf<LyricLine>()
    for (line in text.lineSequence()) {
        val trimmed = line.trim()
        val shift = OFFSET.matchEntire(trimmed)
        if (shift != null) {
            offset = shift.groupValues[1].toLong().milliseconds
            continue
        }
        val starts = mutableListOf<Duration>()
        var end = 0
        while (true) {
            val stamp = STAMP.matchAt(trimmed, end) ?: break
            val (minutes, seconds, fraction) = stamp.destructured
            // « .5 » vaut 500 ms, « .05 » vaut 50 ms.
            starts += minutes.toInt().minutes + seconds.toInt().seconds + fraction.padEnd(3, '0').toInt().milliseconds
            end = stamp.range.last + 1
        }
        if (starts.isEmpty()) continue
        val words = trimmed.substring(end).replace(WORD_STAMP, "").trim()
        starts.forEach { lines += LyricLine(it, words) }
    }
    if (lines.none { it.text.isNotEmpty() }) return null
    // Un décalage positif fait apparaître les paroles plus tôt.
    return Lyrics(lines.map { it.copy(start = (it.start - offset).coerceAtLeast(Duration.ZERO)) }.sortedBy { it.start })
}
