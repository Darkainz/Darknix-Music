package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.back
import org.darknix.music.ui.resources.library_write_failed
import org.darknix.music.ui.resources.now_playing
import org.jetbrains.compose.resources.stringResource

private val WIDE_FROM = 840.dp

/** [state] et [controller] valent null tant que le service de lecture n'est pas joint. */
@Composable
fun App(
    state: AppState?,
    controller: PlaybackController?,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.background)) {
        val wide = maxWidth >= WIDE_FROM
        if (state == null || controller == null) {
            Label(stringResource(Res.string.app_name), Modifier.align(Alignment.Center), Type.title)
            return@BoxWithConstraints
        }
        val entry = state.current
        // En large, les marges couvrent la zone que certaines télés rognent (5 %).
        val margins =
            if (wide) {
                Modifier.padding(horizontal = 48.dp, vertical = 27.dp)
            } else {
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            }
        CompositionLocalProvider(LocalArtworks provides state.artworks, LocalFocusMemory provides entry.focus) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().then(margins)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    // Chaque écran repart de zéro ; ce qui doit rester est dans l'entrée de la pile.
                    key(entry.id) {
                        when (val screen = entry.screen) {
                            Screen.Home -> HomeScreen(state)
                            is Screen.Results -> ResultsScreen(state, screen, controller)
                            is Screen.PlaylistDetail -> PlaylistScreen(state, screen, controller)
                            is Screen.AlbumDetail -> AlbumScreen(state, screen, controller)
                            is Screen.ArtistDetail -> ArtistScreen(state, screen)
                            Screen.NowPlaying -> NowPlayingScreen(state, controller, wide)
                            is Screen.Favorites -> FavoritesScreen(state, screen, controller)
                            is Screen.Recents -> RecentsScreen(state, screen, controller)
                            is Screen.Playlists -> PlaylistsScreen(state, screen)
                            is Screen.LocalPlaylist -> LocalPlaylistScreen(state, screen, controller)
                            is Screen.ConfirmDeletion -> ConfirmDeletionScreen(state, screen)
                            Screen.ConfirmHistoryClearing -> ConfirmHistoryClearingScreen(state)
                        }
                    }
                }
                if (state.writeFailed) {
                    Label(stringResource(Res.string.library_write_failed), color = Palette.error, maxLines = 2)
                }
                // Recréée avec chaque écran : sinon, seule à survivre, elle prendrait le focus au passage.
                if (entry.screen != Screen.NowPlaying) key(entry.id) { NowPlayingBar(state, controller) }
            }
        }
    }
}

/** Retour (pour le doigt et la souris) et titre de l'écran. */
@Composable
internal fun Header(
    state: AppState,
    title: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(stringResource(Res.string.back), { state.back() }, Modifier.provisionalFocus())
        Label(title, Modifier.weight(1f), Type.heading)
    }
}

@Composable
private fun NowPlayingBar(
    state: AppState,
    controller: PlaybackController,
) {
    val playback by controller.state.collectAsState()
    val track = playback.queue.current ?: return
    Pressable(
        onClick = state::openNowPlaying,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).rememberedFocus("bar"),
        color = Palette.surface,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(track.artworkUrl, Modifier.size(44.dp))
            Column(Modifier.weight(1f)) {
                Label(track.title)
                val error = playback.error
                Label(
                    stringResource(error?.label() ?: playback.status.label()),
                    style = Type.detail,
                    color = if (error == null) Palette.textDim else Palette.error,
                    maxLines = 2,
                )
            }
            Label(stringResource(Res.string.now_playing), color = Palette.accent)
        }
    }
}
