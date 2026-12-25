package org.darknix.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.darknix.music.domaine.Track
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.add_to_title
import org.darknix.music.ui.resources.cancel
import org.darknix.music.ui.resources.clear
import org.darknix.music.ui.resources.clear_history
import org.darknix.music.ui.resources.confirm_clear_history
import org.darknix.music.ui.resources.confirm_delete_playlist
import org.darknix.music.ui.resources.create
import org.darknix.music.ui.resources.delete
import org.darknix.music.ui.resources.delete_playlist
import org.darknix.music.ui.resources.empty_favorites
import org.darknix.music.ui.resources.empty_local_playlist
import org.darknix.music.ui.resources.empty_recents
import org.darknix.music.ui.resources.favorites
import org.darknix.music.ui.resources.library_failed
import org.darknix.music.ui.resources.library_newer
import org.darknix.music.ui.resources.loading
import org.darknix.music.ui.resources.no_playlists
import org.darknix.music.ui.resources.play_all
import org.darknix.music.ui.resources.playlist_name
import org.darknix.music.ui.resources.recently_played
import org.darknix.music.ui.resources.remove
import org.darknix.music.ui.resources.tab_playlists
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FavoritesScreen(
    state: AppState,
    screen: Screen.Favorites,
    controller: PlaybackController,
) {
    val tracks by screen.tracks.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Header(state, stringResource(Res.string.favorites))
        LibraryContent(tracks) { values ->
            LibraryTracks(
                state,
                values,
                controller,
                emptyText = stringResource(Res.string.empty_favorites),
                onRemove = { state.setFavorite(it, false) },
            )
        }
    }
}

@Composable
internal fun RecentsScreen(
    state: AppState,
    screen: Screen.Recents,
    controller: PlaybackController,
) {
    val tracks by screen.tracks.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Header(state, stringResource(Res.string.recently_played))
        LibraryContent(tracks) { values ->
            LibraryTracks(state, values, controller, emptyText = stringResource(Res.string.empty_recents)) {
                Button(
                    stringResource(Res.string.clear_history),
                    state::askToClearHistory,
                    Modifier.rememberedFocus("clearHistory"),
                )
            }
        }
    }
}

@Composable
internal fun LocalPlaylistScreen(
    state: AppState,
    screen: Screen.LocalPlaylist,
    controller: PlaybackController,
) {
    val tracks by screen.tracks.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Header(state, screen.playlist.title)
        LibraryContent(tracks) { values ->
            LibraryTracks(
                state,
                values,
                controller,
                emptyText = stringResource(Res.string.empty_local_playlist),
                onRemove = { state.removeFromPlaylist(screen.playlist.id, it.id) },
                // Même vide, la playlist doit pouvoir être supprimée.
                actionsWhenEmpty = true,
            ) {
                Button(
                    stringResource(Res.string.delete_playlist),
                    { state.askToDelete(screen.playlist) },
                    Modifier.rememberedFocus("deletePlaylist"),
                )
            }
        }
    }
}

@Composable
internal fun PlaylistsScreen(
    state: AppState,
    screen: Screen.Playlists,
) {
    val playlists by screen.playlists.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val adding = screen.adding
    Column(Modifier.fillMaxSize()) {
        Header(
            state,
            if (adding == null) {
                stringResource(Res.string.tab_playlists)
            } else {
                stringResource(Res.string.add_to_title, adding.title)
            },
        )
        LibraryContent(playlists) { values ->
            val create = {
                keyboard?.hide()
                state.createPlaylist()
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextInput(
                    text = screen.name,
                    hint = stringResource(Res.string.playlist_name),
                    imeAction = ImeAction.Done,
                    onSubmit = create,
                    modifier = Modifier.weight(1f).rememberedFocus("name", isDefault = values.isEmpty()),
                )
                Button(stringResource(Res.string.create), { create() }, Modifier.rememberedFocus("create"))
            }
            FollowRows(values.map { it.id }, state.current.list)
            if (values.isEmpty()) Message(stringResource(Res.string.no_playlists))
            LazyColumn(Modifier.fillMaxSize(), state = state.current.list) {
                itemsIndexed(values, key = { _, playlist -> playlist.id }) { index, playlist ->
                    ListRow(
                        title = playlist.title,
                        detail = "",
                        artworkUrl = playlist.artworkUrl,
                        onClick = {
                            if (adding == null) state.open(playlist, local = true) else state.addTo(playlist)
                        },
                        modifier = Modifier.rememberedFocus(ROW + playlist.id, isDefault = index == 0),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ConfirmDeletionScreen(
    state: AppState,
    screen: Screen.ConfirmDeletion,
) {
    Confirmation(
        state,
        question = stringResource(Res.string.confirm_delete_playlist, screen.playlist.title),
        action = stringResource(Res.string.delete),
        onConfirm = state::confirmDeletion,
    )
}

@Composable
internal fun ConfirmHistoryClearingScreen(state: AppState) {
    Confirmation(
        state,
        question = stringResource(Res.string.confirm_clear_history),
        action = stringResource(Res.string.clear),
        onConfirm = state::confirmHistoryClearing,
    )
}

/** Un écran plutôt qu'une fenêtre : le retour et le focus s'y comportent comme ailleurs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Confirmation(
    state: AppState,
    question: String,
    action: String,
    onConfirm: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Label(question, style = Type.heading, maxLines = 4)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // « Annuler » d'abord : un appui de trop sur OK ne supprime rien.
            Button(
                stringResource(Res.string.cancel),
                { state.back() },
                Modifier.rememberedFocus("cancel", isDefault = true),
            )
            Button(action, onConfirm, Modifier.rememberedFocus("confirm"))
        }
    }
}

@Composable
private fun <T> LibraryContent(
    list: LibraryList<T>,
    content: @Composable (List<T>) -> Unit,
) {
    when (list) {
        LibraryList.Loading -> Message(stringResource(Res.string.loading))
        is LibraryList.Failed ->
            Message(
                stringResource(
                    if (list.failure == LibraryFailure.NEWER) {
                        Res.string.library_newer
                    } else {
                        Res.string.library_failed
                    },
                ),
            )

        is LibraryList.Items -> content(list.values)
    }
}

/**
 * « Tout lire », les autres actions de l'écran, puis les titres. Les lignes sont désignées par leur titre,
 * pas par leur place : les listes de la bibliothèque changent sous les yeux.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryTracks(
    state: AppState,
    tracks: List<Track>,
    controller: PlaybackController,
    emptyText: String,
    onRemove: ((Track) -> Unit)? = null,
    actionsWhenEmpty: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    val play = { index: Int ->
        controller.playAll(tracks, index)
        state.openNowPlaying()
    }
    FollowRows(tracks.map { it.id }, state.current.list)
    if (tracks.isNotEmpty() || actionsWhenEmpty) {
        FlowRow(
            Modifier.padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (tracks.isNotEmpty()) {
                Button(
                    stringResource(Res.string.play_all),
                    { play(0) },
                    Modifier.rememberedFocus("playAll", isDefault = true),
                )
            }
            actions()
        }
    }
    if (tracks.isEmpty()) {
        Message(emptyText)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = state.current.list) {
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ListRow(
                    title = track.title,
                    detail = track.artistNames(),
                    artworkUrl = track.artworkUrl,
                    trailing = track.duration?.format().orEmpty(),
                    onClick = { play(index) },
                    modifier = Modifier.weight(1f).rememberedFocus(ROW + track.id),
                )
                if (onRemove != null) {
                    Button(
                        stringResource(Res.string.remove),
                        { onRemove(track) },
                        Modifier.padding(start = 8.dp).rememberedFocus(REMOVE + track.id),
                    )
                }
            }
        }
    }
}

/** Garde le focus sur une ligne quand la liste change, et fait défiler jusqu'à la ligne qui l'attend. */
@Composable
private fun FollowRows(
    ids: List<String>,
    list: LazyListState,
) {
    val memory = LocalFocusMemory.current
    LaunchedEffect(ids) {
        memory.follow(ids)
        val awaited = memory.awaitedRow(ids) ?: return@LaunchedEffect
        // La liste doit avoir été mesurée pour savoir ce qu'elle montre.
        withFrameNanos { }
        if (list.layoutInfo.visibleItemsInfo.none { it.index == awaited }) list.scrollToItem(awaited)
    }
}
