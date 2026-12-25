package org.darknix.music.domaine

import kotlin.time.Duration

data class Track(
    val id: String,
    val title: String,
    val artists: List<Artist>,
    val album: Album? = null,
    val duration: Duration? = null,
    val artworkUrl: String? = null,
)

data class Album(
    /** Null quand la source donne le nom sans la page. */
    val id: String?,
    val title: String,
    val artists: List<Artist> = emptyList(),
    val artworkUrl: String? = null,
)

data class Artist(
    /** Null quand la source donne le nom sans la page. */
    val id: String?,
    val name: String,
    val artworkUrl: String? = null,
)

/** Playlist de la source ou créée sur l'appareil. */
data class Playlist(
    val id: String,
    val title: String,
    val artworkUrl: String? = null,
)

data class AlbumPage(
    val album: Album,
    val tracks: List<Track>,
)

data class ArtistPage(
    val artist: Artist,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
)

data class PlaylistPage(
    val playlist: Playlist,
    val tracks: List<Track>,
)

data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** Jeton opaque pour la page suivante des titres ; null s'il n'y en a pas. */
    val continuation: String? = null,
    /** Panne de la recherche des artistes et des playlists : leurs listes vides ne veulent rien dire. */
    val catalogError: MusicError? = null,
    /** Panne de la recherche des albums, faite à part. */
    val albumsError: MusicError? = null,
)

data class StreamInfo(
    val url: String,
    val mimeType: String,
    val headers: Map<String, String> = emptyMap(),
    /** Taille totale en octets, si la source la connaît. */
    val contentLength: Long? = null,
    /** Taille maximale d'une requête « Range » : le flux se lit par plages bornées. */
    val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
) {
    // L'URL signée contient l'adresse IP : elle ne doit pas finir dans un journal.
    override fun toString(): String = "StreamInfo(mimeType=$mimeType, contentLength=$contentLength)"

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES = 512L * 1024
    }
}

/** Paroles synchronisées. */
data class Lyrics(
    val lines: List<LyricLine>,
)

data class LyricLine(
    val start: Duration,
    val text: String,
)
