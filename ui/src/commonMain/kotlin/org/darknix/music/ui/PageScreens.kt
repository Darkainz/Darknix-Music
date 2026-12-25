package org.darknix.music.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.darknix.music.domaine.Track
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.empty_album
import org.darknix.music.ui.resources.empty_artist
import org.darknix.music.ui.resources.empty_playlist
import org.darknix.music.ui.resources.play_all
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaylistScreen(
    state: AppState,
    screen: Screen.PlaylistDetail,
    controller: PlaybackController,
) {
    Column(Modifier.fillMaxSize()) {
        Header(state, screen.playlist.title)
        LoadContent(screen.page.state, stringResource(Res.string.empty_playlist), screen.page::retry) { page ->
            Tracks(state, page.tracks, controller)
        }
    }
}

@Composable
internal fun AlbumScreen(
    state: AppState,
    screen: Screen.AlbumDetail,
    controller: PlaybackController,
) {
    Column(Modifier.fillMaxSize()) {
        Header(state, screen.album.title)
        LoadContent(screen.page.state, stringResource(Res.string.empty_album), screen.page::retry) { page ->
            Tracks(state, page.tracks, controller)
        }
    }
}

/** « Tout lire », puis les titres : un choix lit la liste à partir de lui. */
@Composable
private fun Tracks(
    state: AppState,
    tracks: List<Track>,
    controller: PlaybackController,
) {
    val play = { index: Int ->
        controller.playAll(tracks, index)
        state.openNowPlaying()
    }
    Button(
        stringResource(Res.string.play_all),
        { play(0) },
        Modifier.padding(bottom = 8.dp).rememberedFocus("playAll", isDefault = true),
    )
    LazyColumn(Modifier.fillMaxSize(), state = state.current.list) {
        // Une liste peut répéter un titre : la position fait partie de la clé.
        itemsIndexed(tracks, key = { index, track -> "$index:${track.id}" }) { index, track ->
            ListRow(
                title = track.title,
                detail = track.artistNames(),
                artworkUrl = track.artworkUrl,
                trailing = track.duration?.format().orEmpty(),
                onClick = { play(index) },
                modifier = Modifier.rememberedFocus("track:$index"),
            )
        }
    }
}

/** Les playlists de l'artiste : ses albums et ses titres ne sont pas repris sur sa page. */
@Composable
internal fun ArtistScreen(
    state: AppState,
    screen: Screen.ArtistDetail,
) {
    Column(Modifier.fillMaxSize()) {
        Header(state, screen.artist.name)
        LoadContent(screen.page.state, stringResource(Res.string.empty_artist), screen.page::retry) { page ->
            LazyColumn(Modifier.fillMaxSize(), state = state.current.list) {
                itemsIndexed(page.playlists, key = { _, playlist -> playlist.id }) { index, playlist ->
                    ListRow(
                        title = playlist.title,
                        detail = "",
                        artworkUrl = playlist.artworkUrl,
                        onClick = { state.open(playlist) },
                        modifier = Modifier.rememberedFocus("playlist:${playlist.id}", isDefault = index == 0),
                    )
                }
            }
        }
    }
}
