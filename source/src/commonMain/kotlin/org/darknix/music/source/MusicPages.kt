package org.darknix.music.source

import com.metrolist.innertubex.pages.AlbumItem
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.ItemsPage
import com.metrolist.innertubex.pages.PageContinuation
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.SearchPage
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.AlbumPage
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

/** Artistes et playlists de la recherche sans filtre ; titres et albums ont chacun la leur. */
internal fun SearchPage.toSearchResults() =
    SearchResults(
        artists = items.filterIsInstance<ArtistItem>().map { it.toDomain() }.distinctBy { it.id },
        playlists = items.filterIsInstance<PlaylistItem>().map { it.toDomain() }.distinctBy { it.id },
    )

internal fun SearchPage.toAlbums(): List<Album> =
    items.filterIsInstance<AlbumItem>().map { it.toDomain() }.distinctBy { it.id }

internal fun SearchPage.toSongResults() = songResults(items, continuation)

internal fun ItemsPage<YTItem>.toSongResults() = songResults(items, continuation)

private fun songResults(
    items: List<YTItem>,
    continuation: PageContinuation?,
) = SearchResults(
    tracks = items.filterIsInstance<SongItem>().map { it.toDomain() }.distinctBy { it.id },
    continuation = continuation?.toOpaque(),
)

internal fun WebParser.Page.toSongResults() = SearchResults(tracks = tracks, continuation = continuation)

// Le jeton de YouTube Music voyage avec son identifiant de visiteur, et ne doit pas être pris pour un jeton du
// YouTube classique : les deux ne s'échangent pas.
private const val MUSIC_TOKEN = "music\n"

internal fun PageContinuation.toOpaque(): String = MUSIC_TOKEN + token + "\n" + visitorData.orEmpty()

/** Null pour un jeton du YouTube classique. */
internal fun musicContinuation(opaque: String): PageContinuation? {
    if (!opaque.startsWith(MUSIC_TOKEN)) return null
    val parts = opaque.removePrefix(MUSIC_TOKEN).split('\n', limit = 2)
    return PageContinuation(parts[0], parts.getOrNull(1)?.takeIf(String::isNotEmpty))
}

/** La radio commence souvent par le titre de départ. */
internal fun List<SongItem>.toRelated(seed: String): List<Track> =
    map { it.toDomain() }.filter { it.id != seed }.distinctBy { it.id }

/** Les titres d'une page d'album taisent souvent la pochette et les artistes : ceux de l'album valent pour eux. */
internal fun albumPageOf(
    album: Album,
    tracks: List<Track>,
) = AlbumPage(
    album,
    tracks.map {
        it.copy(
            artists = it.artists.ifEmpty { album.artists },
            album = album,
            artworkUrl = it.artworkUrl ?: album.artworkUrl,
        )
    },
)

/**
 * Les titres restent utiles quand le reste de YouTube Music échoue, mais sa panne n'est pas une absence de
 * résultat.
 */
internal fun mergeSearch(
    songs: SearchResults,
    catalog: Outcome<SearchResults>,
    albums: Outcome<List<Album>>,
): SearchResults {
    val others =
        when (catalog) {
            is Outcome.Success -> catalog.value
            is Outcome.Failure -> SearchResults(catalogError = catalog.error)
        }
    return others.copy(
        tracks = songs.tracks,
        continuation = songs.continuation,
        albums = (albums as? Outcome.Success)?.value.orEmpty(),
        albumsError = (albums as? Outcome.Failure)?.error,
    )
}

internal fun AlbumItem.toDomain() =
    Album(
        id = id,
        title = title,
        artists = artists.map { Artist(it.id, it.name) },
        artworkUrl = thumbnail?.let(::absoluteUrl),
    )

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
