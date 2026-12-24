package org.darknix.music.source

import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.domaine.SearchResults
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track

/** Catalogue et flux audio. */
interface MusicSource {
    suspend fun search(query: String): Outcome<SearchResults>

    /** Page suivante des titres : [SearchResults.continuation] de la précédente. Ne remplit que les titres. */
    suspend fun searchMore(continuation: String): Outcome<SearchResults>

    /** Octets d'une pochette (JPEG, PNG ou WebP), à décoder par l'appelant. */
    suspend fun artwork(url: String): Outcome<ByteArray>

    suspend fun album(id: String): Outcome<AlbumPage>

    suspend fun artist(id: String): Outcome<ArtistPage>

    suspend fun playlist(id: String): Outcome<PlaylistPage>

    suspend fun stream(trackId: String): Outcome<StreamInfo>

    /** Titres proches, pour continuer quand la file d'attente est finie. */
    suspend fun related(trackId: String): Outcome<List<Track>>
}
