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

    private fun songs(continuation: String?) = SearchResults(tracks = tracks, continuation = continuation)

    @Test
    fun anAlbumFailureDoesNotHideTheRest() {
        val artists = listOf(Artist("a", "nom"))
        val results =
            mergeSearch(
                songs(null),
                Outcome.Success(SearchResults(artists = artists)),
                Outcome.Failure(MusicError.SOURCE_FAILURE),
            )

        assertEquals(artists, results.artists)
        assertEquals(MusicError.SOURCE_FAILURE, results.albumsError)
        assertNull(results.catalogError)
    }

    @Test
    fun aMusicFailureKeepsTheTracksAndIsReported() {
        val results = mergeSearch(songs("suite"), Outcome.Failure(MusicError.NO_NETWORK), Outcome.Success(emptyList()))

        assertEquals(tracks, results.tracks)
        assertEquals("suite", results.continuation)
        assertEquals(MusicError.NO_NETWORK, results.catalogError)
    }

    @Test
    fun aMusicSuccessHasNoError() {
        val artists = listOf(Artist("a", "nom"))
        val results =
            mergeSearch(songs(null), Outcome.Success(SearchResults(artists = artists)), Outcome.Success(emptyList()))

        assertEquals(artists, results.artists)
        assertEquals(tracks, results.tracks)
        assertNull(results.catalogError)
    }
}
