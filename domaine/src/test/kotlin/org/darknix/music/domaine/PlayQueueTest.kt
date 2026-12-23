package org.darknix.music.domaine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayQueueTest {
    private val tracks = listOf("a", "b", "c").map { Track(it, it, emptyList()) }
    private val queue = PlayQueue(tracks, 1)

    @Test
    fun currentFollowsIndex() {
        assertEquals("b", queue.current?.id)
        assertNull(PlayQueue(tracks).current)
        assertNull(PlayQueue().current)
    }

    @Test
    fun nextAndPreviousStopAtBothEnds() {
        assertEquals("c", queue.next()?.current?.id)
        assertNull(queue.next()?.next())
        assertEquals("a", queue.previous()?.current?.id)
        assertNull(queue.previous()?.previous())
    }

    @Test
    fun withoutCurrentTrackNextStartsAtTheBeginning() {
        assertEquals("a", PlayQueue(tracks).next()?.current?.id)
        assertNull(PlayQueue(tracks).previous())
        assertNull(PlayQueue().next())
    }

    @Test
    fun jumpRejectsOutOfRange() {
        assertEquals("c", queue.jumpTo(2)?.current?.id)
        assertNull(queue.jumpTo(3))
        assertNull(queue.jumpTo(-1))
    }

    @Test
    fun appendKeepsTheCurrentTrack() {
        val longer = queue.append(listOf(Track("d", "d", emptyList())))
        assertEquals(listOf("a", "b", "c", "d"), longer.tracks.map { it.id })
        assertEquals("b", longer.current?.id)
    }
}
