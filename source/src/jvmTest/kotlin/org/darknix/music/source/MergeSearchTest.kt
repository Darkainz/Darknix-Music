package org.darknix.music.source

import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MergeSearchTest {
    private val tracks = listOf(Track("1", "titre", emptyList()))

    @Test
    fun aMusicFailureKeepsTheTracksAndIsReported() {
        val results = mergeSearch(tracks, "suite", Outcome.Failure(MusicError.NO_NETWORK))

        assertEquals(tracks, results.tracks)
        assertEquals("suite", results.continuation)
        assertEquals(MusicError.NO_NETWORK, results.catalogError)
    }

    @Test
    fun aMusicSuccessHasNoError() {
        val artists = listOf(Artist("a", "nom"))
        val results = mergeSearch(tracks, null, Outcome.Success(SearchResults(artists = artists)))

        assertEquals(artists, results.artists)
        assertEquals(tracks, results.tracks)
        assertNull(results.catalogError)
    }
}
