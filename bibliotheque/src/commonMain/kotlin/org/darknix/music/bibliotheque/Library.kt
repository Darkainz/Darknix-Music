package org.darknix.music.bibliotheque

import kotlinx.coroutines.flow.Flow
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.Track

/** Favoris, playlists et historique enregistrés sur l'appareil. */
interface Library {
    val favorites: Flow<List<Track>>
    val playlists: Flow<List<Playlist>>

    /** Titres écoutés, le plus récent en premier, 100 au plus. */
    val history: Flow<List<Track>>

    fun playlistTracks(playlistId: String): Flow<List<Track>>

    suspend fun setFavorite(
        track: Track,
        favorite: Boolean,
    )

    suspend fun createPlaylist(title: String): Playlist

    suspend fun deletePlaylist(playlistId: String)

    suspend fun addToPlaylist(
        playlistId: String,
        track: Track,
    )

    suspend fun removeFromPlaylist(
        playlistId: String,
        trackId: String,
    )

    suspend fun addToHistory(track: Track)

    suspend fun clearHistory()
}
