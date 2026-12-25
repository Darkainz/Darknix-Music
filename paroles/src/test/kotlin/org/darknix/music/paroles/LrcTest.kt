package org.darknix.music.paroles

import org.darknix.music.domaine.LyricLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

private fun line(
    millis: Int,
    text: String,
) = LyricLine(millis.milliseconds, text)

class LrcTest {
    @Test
    fun readsStampsInTheirUsualForms() =
        assertEquals(
            listOf(line(1_000, "a"), line(2_500, "b"), line(3_050, "c"), line(64_005, "d"), line(65_000, "")),
            parseLrc("[00:01]a\r\n[00:02.5] b\n[00:03:05]c\n [01:04.005]  d \n[01:05.00]")?.lines,
        )

    @Test
    fun aLineWithSeveralStampsIsRepeatedAtEachTime() =
        assertEquals(
            listOf(line(1_000, "refrain"), line(2_000, "couplet"), line(3_000, "refrain")),
            parseLrc("[00:01.00][00:03.00] refrain\n[00:02.00] couplet")?.lines,
        )

    @Test
    fun ignoresTagsBrokenLinesAndWordStamps() =
        assertEquals(
            listOf(line(1_000, "deux mots")),
            parseLrc("[ar:X]\nsans horodatage\n[00:99.00]faux\n[0x:01]faux\n[00:01.00] <00:01.00>deux <00:01.50>mots")
                ?.lines,
        )

    @Test
    fun aPositiveOffsetShowsTheLinesEarlier() {
        assertEquals(listOf(line(0, "a"), line(1_500, "b")), parseLrc("[offset:+500]\n[00:00.20]a\n[00:02.00]b")?.lines)
        assertEquals(listOf(line(2_500, "b")), parseLrc("[offset:-500]\n[00:02.00]b")?.lines)
    }

    @Test
    fun textWithoutAnyTimedWordsGivesNothing() {
        assertNull(parseLrc(""))
        assertNull(parseLrc("paroles sans horodatage"))
        assertNull(parseLrc("[00:01.00]\n[00:02.00] "))
    }
}
