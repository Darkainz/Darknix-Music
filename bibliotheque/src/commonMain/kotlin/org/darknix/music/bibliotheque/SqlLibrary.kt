package org.darknix.music.bibliotheque

import app.cash.sqldelight.Query
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.darknix.music.bibliotheque.db.LibraryDatabase
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.Track
import kotlin.time.Duration.Companion.milliseconds

private const val HISTORY_LIMIT = 100L

/**
 * [Library] dans la base SQLite ouverte par [driver]. Une seule instance par base : les listes ne suivent que
 * les écritures faites par elle. [dispatcher] ne doit exécuter qu'une tâche à la fois.
 */
internal class SqlLibrary(
    private val driver: SqlDriver,
    private val dispatcher: CoroutineDispatcher,
    private val newId: () -> String,
) : Library,
    AutoCloseable {
    private val database = LibraryDatabase(driver)
    private val queries = database.libraryQueries

    override val favorites: Flow<List<Track>> = queries.selectFavorites(::TrackRow).asTracks()

    override val playlists: Flow<List<Playlist>> =
        queries.selectPlaylists { id, title -> Playlist(id, title) }.asList()

    override val history: Flow<List<Track>> = queries.selectHistory(::TrackRow).asTracks()

    override fun playlistTracks(playlistId: String): Flow<List<Track>> =
        queries.selectPlaylistTracks(playlistId, ::TrackRow).asTracks()

    override suspend fun setFavorite(
        track: Track,
        favorite: Boolean,
    ) = write {
        if (favorite) {
            save(track)
            queries.insertFavorite(track.id)
        } else {
            queries.deleteFavorite(track.id)
            queries.deleteOrphanTracks()
        }
    }

    override suspend fun createPlaylist(title: String): Playlist {
        val playlist = Playlist(newId(), title)
        write { queries.insertPlaylist(playlist.id, playlist.title) }
        return playlist
    }

    override suspend fun deletePlaylist(playlistId: String) =
        write {
            queries.deletePlaylist(playlistId)
            queries.deleteOrphanTracks()
        }

    /** Sans effet si la playlist n'existe plus. */
    override suspend fun addToPlaylist(
        playlistId: String,
        track: Track,
    ) = write {
        if (queries.countPlaylist(playlistId).executeAsOne() > 0) {
            save(track)
            queries.insertPlaylistTrack(playlistId = playlistId, trackId = track.id)
        }
    }

    override suspend fun removeFromPlaylist(
        playlistId: String,
        trackId: String,
    ) = write {
        queries.deletePlaylistTrack(playlistId, trackId)
        queries.deleteOrphanTracks()
    }

    override suspend fun addToHistory(track: Track) =
        write {
            save(track)
            queries.deleteHistoryEntry(track.id)
            queries.insertHistory(track.id)
            queries.trimHistory(HISTORY_LIMIT)
            queries.deleteOrphanTracks()
        }

    override suspend fun clearHistory() =
        write {
            queries.clearHistory()
            queries.deleteOrphanTracks()
        }

    override fun close() = driver.close()

    private suspend fun write(block: () -> Unit) = withContext(dispatcher) { database.transaction { block() } }

    /**
     * Enregistre le titre sans jamais le remplacer. Ce que la nouvelle version ignore (durée, album, pochette,
     * artistes) garde sa valeur connue : le repli vers une vidéo équivalente en dépend.
     */
    private fun save(track: Track) {
        queries.insertTrackIfAbsent(track.id, track.title)
        val known = queries.selectTrack(track.id).executeAsOne()
        val album = track.album
        queries.updateTrack(
            title = track.title,
            albumId = if (album != null) album.id else known.album_id,
            albumTitle = if (album != null) album.title else known.album_title,
            albumArtworkUrl = if (album != null) album.artworkUrl else known.album_artwork_url,
            durationMs = track.duration?.inWholeMilliseconds ?: known.duration_ms,
            artworkUrl = track.artworkUrl ?: known.artwork_url,
            id = track.id,
        )
        if (track.artists.isEmpty()) return
        queries.deleteArtists(track.id)
        track.artists.forEachIndexed { position, artist ->
            queries.insertArtist(track.id, position.toLong(), artist.id, artist.name, artist.artworkUrl)
        }
    }

    /** La requête, relue après chaque écriture qui touche ses tables. */
    private fun <T : Any> Query<T>.asList(): Flow<List<T>> =
        callbackFlow {
            val listener = Query.Listener { trySend(Unit) }
            addListener(listener)
            trySend(Unit)
            awaitClose { removeListener(listener) }
        }.conflate()
            .map { executeAsList() }
            .flowOn(dispatcher)
            .distinctUntilChanged()

    private fun Query<TrackRow>.asTracks(): Flow<List<Track>> = asList().map { it.toTracks() }
}

/** Un titre et l'un de ses artistes : la requête donne une ligne par artiste. */
private data class TrackRow(
    val id: String,
    val title: String,
    val albumId: String?,
    val albumTitle: String?,
    val albumArtworkUrl: String?,
    val durationMs: Long?,
    val artworkUrl: String?,
    val artistId: String?,
    val artistName: String?,
    val artistArtworkUrl: String?,
)

/** Les lignes d'un même titre se suivent. */
private fun List<TrackRow>.toTracks(): List<Track> =
    groupBy { it.id }.values.map { rows ->
        val row = rows.first()
        Track(
            id = row.id,
            title = row.title,
            artists = rows.mapNotNull { r -> r.artistName?.let { Artist(r.artistId, it, r.artistArtworkUrl) } },
            album = row.albumTitle?.let { Album(row.albumId, it, artworkUrl = row.albumArtworkUrl) },
            duration = row.durationMs?.milliseconds,
            artworkUrl = row.artworkUrl,
        )
    }
