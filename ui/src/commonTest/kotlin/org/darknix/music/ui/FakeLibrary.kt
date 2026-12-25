package org.darknix.music.ui

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.darknix.music.bibliotheque.Library
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.Track

/** Bibliothèque en mémoire. [broken] fait échouer les écritures, avec un message qui ne doit pas ressortir. */
internal class FakeLibrary : Library {
    var broken = false
    val added = mutableListOf<String>()
    private val favoriteTracks = MutableStateFlow(emptyList<Track>())
    private val playlistList = MutableStateFlow(emptyList<Playlist>())
    private val contents = MutableStateFlow(emptyMap<String, List<Track>>())
    private val played = MutableStateFlow(emptyList<Track>())

    override val favorites: Flow<List<Track>> = favoriteTracks
    override val playlists: Flow<List<Playlist>> = playlistList
    override val history: Flow<List<Track>> = played

    override fun playlistTracks(playlistId: String) = contents.map { it[playlistId].orEmpty() }

    private fun write() {
        if (broken) error("/secret/path")
    }

    override suspend fun setFavorite(
        track: Track,
        favorite: Boolean,
    ) {
        write()
        favoriteTracks.update { list -> list.filter { it.id != track.id } + listOfNotNull(track.takeIf { favorite }) }
    }

    override suspend fun createPlaylist(title: String): Playlist {
        write()
        val playlist = Playlist("p${playlistList.value.size}", title)
        playlistList.update { it + playlist }
        return playlist
    }

    override suspend fun deletePlaylist(playlistId: String) {
        write()
        playlistList.update { list -> list.filter { it.id != playlistId } }
    }

    override suspend fun addToPlaylist(
        playlistId: String,
        track: Track,
    ) {
        write()
        contents.update { it + (playlistId to it[playlistId].orEmpty() + track) }
    }

    override suspend fun removeFromPlaylist(
        playlistId: String,
        trackId: String,
    ) {
        write()
        contents.update { all -> all + (playlistId to all[playlistId].orEmpty().filter { it.id != trackId }) }
    }

    override suspend fun addToHistory(track: Track) {
        write()
        added += track.id
        played.update { list -> listOf(track) + list.filter { it.id != track.id } }
    }

    override suspend fun clearHistory() {
        write()
        played.value = emptyList()
    }
}
