package org.darknix.music.source

import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.ItemsPage
import com.metrolist.innertubex.pages.PageContinuation
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.SearchPage
import com.metrolist.innertubex.pages.Section
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.Playlist
import kotlin.test.Test
import kotlin.test.assertEquals
import com.metrolist.innertubex.pages.ArtistPage as LibraryArtistPage

class MusicPagesTest {
    private val artist = ArtistItem("UCa", "Artiste", "//exemple.test/a.jpg")
    private val playlist = PlaylistItem("VLPLx", "Liste", "https://exemple.test/p.jpg")

    private fun songs(
        range: IntRange,
        token: String?,
    ) = ItemsPage<YTItem>(
        range.map { SongItem("v$it", "Titre $it", null, emptyList()) },
        token?.let(::PageContinuation),
    )

    @Test
    fun searchKeepsArtistsAndPlaylistsWithThumbnails() {
        val song = SongItem("v", "Titre", null, emptyList())
        val results = SearchPage(listOf(Section(null, listOf(song, artist, playlist, artist))), null).toSearchResults()

        assertEquals(emptyList(), results.tracks)
        assertEquals(listOf(Artist("UCa", "Artiste", "https://exemple.test/a.jpg")), results.artists)
        assertEquals(listOf(Playlist("VLPLx", "Liste", "https://exemple.test/p.jpg")), results.playlists)
    }

    @Test
    fun anArtistPageShowsItsPlaylists() {
        val page = LibraryArtistPage(artist, null, null, listOf(Section("Playlists", listOf(playlist, playlist))))

        assertEquals(listOf("VLPLx"), page.toDomain().playlists.map { it.id })
    }

    @Test
    fun aPlaylistStopsAtFiveHundredTracks() =
        runTest {
            var pages = 0
            val tracks =
                collectTracks(songs(0..199, "1")) {
                    pages++
                    songs(200 * pages..200 * pages + 199, "${pages + 1}")
                }

            assertEquals(500, tracks.size)
            assertEquals(2, pages)
        }

    @Test
    fun pagesWithoutTracksStopAtTheMaximumPageCount() =
        runTest {
            var calls = 0
            collectTracks(ItemsPage<YTItem>(emptyList(), PageContinuation("0"))) {
                ItemsPage<YTItem>(emptyList(), PageContinuation("${++calls}")).takeIf { calls < 100 }
            }

            assertEquals(MAX_PLAYLIST_PAGES - 1, calls)
        }

    @Test
    fun aRepeatedTokenOrAFailedPageEndsThePlaylist() =
        runTest {
            assertEquals(2, collectTracks(songs(0..0, "1")) { songs(1..1, "1") }.size)
            assertEquals(1, collectTracks(songs(0..0, "1")) { null }.size)
        }
}
