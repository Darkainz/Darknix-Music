package org.darknix.music.source

import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.ItemsPage
import com.metrolist.innertubex.pages.PageContinuation
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.SearchPage
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.Track
import kotlin.time.Duration.Companion.seconds
import com.metrolist.innertubex.pages.ArtistPage as LibraryArtistPage

// Pages de YouTube Music, lues par la bibliothèque, vers le domaine.

internal const val MAX_PLAYLIST_TRACKS = 500

/** Borne aussi les pages sans titre lisible, qui ne remplissent jamais la liste. */
internal const val MAX_PLAYLIST_PAGES = 20

/** Les titres ne sont pas repris : ils viennent du YouTube classique. */
internal fun SearchPage.toSearchResults() =
    SearchResults(
        artists = items.filterIsInstance<ArtistItem>().map { it.toDomain() }.distinctBy { it.id },
        playlists = items.filterIsInstance<PlaylistItem>().map { it.toDomain() }.distinctBy { it.id },
    )

/** Les titres restent utiles quand YouTube Music échoue, mais sa panne n'est pas une absence de résultat. */
internal fun mergeSearch(
    tracks: List<Track>,
    continuation: String?,
    music: Outcome<SearchResults>,
): SearchResults {
    val others =
        when (music) {
            is Outcome.Success -> music.value
            is Outcome.Failure -> SearchResults(catalogError = music.error)
        }
    return others.copy(tracks = tracks, continuation = continuation)
}

internal fun LibraryArtistPage.toDomain() =
    ArtistPage(
        artist = artist.toDomain(),
        playlists =
            sections
                .flatMap { it.items }
                .filterIsInstance<PlaylistItem>()
                .map { it.toDomain() }
                .distinctBy { it.id },
    )

internal fun ArtistItem.toDomain() = Artist(id, title, thumbnail?.let(::absoluteUrl))

internal fun PlaylistItem.toDomain() = Playlist(id, title, thumbnail?.let(::absoluteUrl))

internal fun SongItem.toDomain() =
    Track(
        id = id,
        title = title,
        artists = artists.map { Artist(it.id, it.name) },
        duration = durationSeconds?.seconds,
        artworkUrl = thumbnail?.let(::absoluteUrl),
    )

/**
 * Les titres de la playlist, page après page, [MAX_PLAYLIST_TRACKS] au plus. [next] renvoie null en cas de panne.
 * YouTube répète parfois le dernier jeton au lieu de finir la liste.
 */
internal suspend fun collectTracks(
    first: ItemsPage<YTItem>,
    next: suspend (PageContinuation) -> ItemsPage<YTItem>?,
): List<Track> {
    val tracks = mutableListOf<Track>()
    val seen = mutableSetOf<String>()
    var page: ItemsPage<YTItem>? = first
    var pages = 1
    while (page != null) {
        tracks += page.items.filterIsInstance<SongItem>().map { it.toDomain() }
        val token = page.continuation
        val full = tracks.size >= MAX_PLAYLIST_TRACKS || pages >= MAX_PLAYLIST_PAGES
        if (full || token == null || !seen.add(token.token)) break
        page = next(token)
        pages++
    }
    return tracks.take(MAX_PLAYLIST_TRACKS)
}
