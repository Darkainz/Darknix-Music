package org.darknix.music.ui

import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import org.darknix.music.source.MusicSource

internal fun tracks(vararg ids: String) = ids.map { Track(it, "titre $it", emptyList()) }

internal class FakeSource : MusicSource {
    var onSearch: suspend (String) -> Outcome<SearchResults> = { Outcome.Success(SearchResults()) }
    var onMore: suspend (String) -> Outcome<SearchResults> = { Outcome.Success(SearchResults()) }
    var onPlaylist: suspend (String) -> Outcome<PlaylistPage> = { Outcome.Failure(MusicError.SOURCE_FAILURE) }

    var onAlbum: suspend (String) -> Outcome<AlbumPage> = { Outcome.Failure(MusicError.SOURCE_FAILURE) }

    override suspend fun search(query: String) = onSearch(query)

    override suspend fun searchMore(continuation: String) = onMore(continuation)

    override suspend fun playlist(id: String) = onPlaylist(id)

    override suspend fun artwork(url: String): Outcome<ByteArray> = Outcome.Failure(MusicError.NO_NETWORK)

    override suspend fun album(id: String): Outcome<AlbumPage> = onAlbum(id)

    override suspend fun artist(id: String): Outcome<ArtistPage> = Outcome.Failure(MusicError.SOURCE_FAILURE)

    override suspend fun stream(track: Track): Outcome<StreamInfo> = Outcome.Failure(MusicError.STREAM_REFUSED)

    override suspend fun related(trackId: String): Outcome<List<Track>> = Outcome.Success(emptyList())
}
