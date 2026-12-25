package org.darknix.music.source

import com.metrolist.innertubex.pages.AlbumItem
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.ArtistRef
import com.metrolist.innertubex.pages.ItemsPage
import com.metrolist.innertubex.pages.PageContinuation
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.SearchPage
import com.metrolist.innertubex.pages.Section
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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

    @Test
    fun songSearchKeepsSongsAndTheirContinuation() {
        val song = SongItem("v", "Titre", "//exemple.test/s.jpg", listOf(ArtistRef("Artiste", "UCa")))
        val page = SearchPage(listOf(Section(null, listOf(song, artist, song))), PageContinuation("jeton", "visiteur"))
        val results = page.toSongResults()

        assertEquals(listOf("v"), results.tracks.map { it.id })
        assertEquals("https://exemple.test/s.jpg", results.tracks.single().artworkUrl)
        val next = musicContinuation(results.continuation!!)!!
        assertEquals("jeton" to "visiteur", next.token to next.visitorData)
        assertNull(musicContinuation("jetonWeb"))
        assertNull(musicContinuation(PageContinuation("j").toOpaque())!!.visitorData)
    }

    @Test
    fun albumSearchMapsAlbumsOnce() {
        val item = AlbumItem("MPREb_a", "Album", "//exemple.test/c.jpg", listOf(ArtistRef("Artiste", "UCa")))
        val albums = SearchPage(listOf(Section(null, listOf(item, artist, item))), null).toAlbums()

        val expected = Album("MPREb_a", "Album", listOf(Artist("UCa", "Artiste")), "https://exemple.test/c.jpg")
        assertEquals(listOf(expected), albums)
    }

    @Test
    fun albumTracksTakeTheArtworkAndArtistsOfTheAlbum() {
        val album = Album("a", "Album", listOf(Artist("UCa", "Artiste")), "https://exemple.test/c.jpg")
        val bare = Track("1", "Un", emptyList())
        val full = Track("2", "Deux", listOf(Artist(null, "Invité")), artworkUrl = "https://exemple.test/2.jpg")
        val tracks = albumPageOf(album, listOf(bare, full)).tracks

        assertEquals(album.artists, tracks[0].artists)
        assertEquals(album.artworkUrl, tracks[0].artworkUrl)
        assertEquals(full.artists, tracks[1].artists)
        assertEquals(full.artworkUrl, tracks[1].artworkUrl)
        assertEquals(album, tracks[0].album)
    }

    @Test
    fun theRadioDropsItsSeedAndRepeats() {
        val items = listOf("seed", "a", "a", "b").map { SongItem(it, it, null, emptyList()) }

        assertEquals(listOf("a", "b"), items.toRelated("seed").map { it.id })
    }
}
