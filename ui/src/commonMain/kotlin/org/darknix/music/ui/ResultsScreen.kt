package org.darknix.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.SearchResults
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.load_more
import org.darknix.music.ui.resources.loading
import org.darknix.music.ui.resources.no_albums
import org.darknix.music.ui.resources.no_results
import org.darknix.music.ui.resources.retry
import org.darknix.music.ui.resources.tab_albums
import org.darknix.music.ui.resources.tab_artists
import org.darknix.music.ui.resources.tab_playlists
import org.darknix.music.ui.resources.tab_tracks
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ResultsScreen(
    state: AppState,
    screen: Screen.Results,
    controller: PlaybackController,
) {
    Column(Modifier.fillMaxSize()) {
        Header(state, screen.search.query)
        SearchBar(state)
        LoadContent(screen.search.state, stringResource(Res.string.no_results), screen.search::retry) { results ->
            Tabs(screen)
            ResultList(state, screen, results, controller)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tabs(screen: Screen.Results) {
    // Quatre onglets ne tiennent pas sur une ligne d'un téléphone étroit.
    FlowRow(
        Modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ResultsTab.entries.forEach { tab ->
            val label =
                when (tab) {
                    ResultsTab.TRACKS -> Res.string.tab_tracks
                    ResultsTab.ALBUMS -> Res.string.tab_albums
                    ResultsTab.ARTISTS -> Res.string.tab_artists
                    ResultsTab.PLAYLISTS -> Res.string.tab_playlists
                }
            Button(
                stringResource(label),
                { screen.tab = tab },
                Modifier.rememberedFocus("tab:${tab.name}"),
                selected = screen.tab == tab,
            )
        }
    }
}

@Composable
private fun ResultList(
    state: AppState,
    screen: Screen.Results,
    results: SearchResults,
    controller: PlaybackController,
) {
    val tab = screen.tab
    val none =
        when (tab) {
            ResultsTab.TRACKS -> results.tracks.isEmpty() && results.continuation == null
            ResultsTab.ALBUMS -> results.albums.isEmpty()
            ResultsTab.ARTISTS -> results.artists.isEmpty()
            ResultsTab.PLAYLISTS -> results.playlists.isEmpty()
        }
    val catalogError =
        when (tab) {
            ResultsTab.TRACKS -> null
            ResultsTab.ALBUMS -> results.albumsError
            ResultsTab.ARTISTS, ResultsTab.PLAYLISTS -> results.catalogError
        }
    if (none && catalogError != null) {
        CatalogError(screen.search, catalogError)
        return
    }
    if (none) {
        // Une liste d'albums vide peut venir de la région : YouTube Music est leur seule source.
        Message(stringResource(if (tab == ResultsTab.ALBUMS) Res.string.no_albums else Res.string.no_results))
        return
    }
    val memory = LocalFocusMemory.current
    LazyColumn(Modifier.fillMaxSize(), state = screen.lists.getValue(tab)) {
        when (tab) {
            ResultsTab.TRACKS -> {
                itemsIndexed(results.tracks, key = { _, track -> track.id }) { index, track ->
                    ListRow(
                        title = track.title,
                        detail = track.artistNames(),
                        artworkUrl = track.artworkUrl,
                        trailing = track.duration?.format().orEmpty(),
                        onClick = {
                            // Un seul titre : la suite vient des titres proches, pas des autres résultats.
                            controller.playAll(listOf(track))
                            state.openNowPlaying()
                        },
                        modifier = Modifier.rememberedFocus("track:${track.id}", isDefault = index == 0),
                    )
                }
                if (results.continuation != null) {
                    item(key = "more") { MoreButton(screen.search, memory) }
                }
            }
            ResultsTab.ALBUMS ->
                itemsIndexed(results.albums, key = { _, album -> album.id.orEmpty() }) { index, album ->
                    ListRow(
                        title = album.title,
                        detail = album.artists.joinToString { it.name },
                        artworkUrl = album.artworkUrl,
                        onClick = { state.open(album) },
                        modifier = Modifier.rememberedFocus("album:${album.id}", isDefault = index == 0),
                    )
                }
            ResultsTab.ARTISTS ->
                itemsIndexed(results.artists, key = { index, artist -> "$index:${artist.id}" }) { index, artist ->
                    ListRow(
                        title = artist.name,
                        detail = "",
                        artworkUrl = artist.artworkUrl,
                        onClick = { state.open(artist) },
                        modifier = Modifier.rememberedFocus("artist:${artist.id}", isDefault = index == 0),
                    )
                }
            ResultsTab.PLAYLISTS ->
                itemsIndexed(results.playlists, key = { _, playlist -> playlist.id }) { index, playlist ->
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

@Composable
private fun CatalogError(
    search: SearchHolder,
    error: MusicError,
) {
    val memory = LocalFocusMemory.current
    Column(Modifier.padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Les titres ont répondu : seul YouTube Music manque, ce n'est pas forcément une panne.
        Label(
            stringResource(error.catalogLabel()),
            color = if (error == MusicError.NO_NETWORK) Palette.error else Palette.textDim,
            maxLines = 5,
        )
        Button(
            stringResource(Res.string.retry),
            {
                memory.reset()
                search.retry()
            },
            // Par défaut seulement si rien n'est choisi : changer d'onglet ne doit pas déplacer le focus.
            Modifier.rememberedFocus("retry", isDefault = true),
        )
    }
}

@Composable
private fun MoreButton(
    search: SearchHolder,
    memory: FocusMemory,
) {
    Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        search.moreError?.let { Label(stringResource(it.label()), color = Palette.error, maxLines = 3) }
        Button(
            stringResource(if (search.loadingMore) Res.string.loading else Res.string.load_more),
            {
                search.loadMore { id ->
                    // Le bouton s'éloigne : le focus passe au premier titre arrivé.
                    if (memory.saved == "more" && id != null) memory.moveTo("track:$id")
                }
            },
            Modifier.rememberedFocus("more"),
        )
    }
}
