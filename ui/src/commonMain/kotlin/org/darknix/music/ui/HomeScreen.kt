package org.darknix.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.favorites
import org.darknix.music.ui.resources.now_playing
import org.darknix.music.ui.resources.recents
import org.darknix.music.ui.resources.search
import org.darknix.music.ui.resources.search_hint
import org.darknix.music.ui.resources.settings
import org.darknix.music.ui.resources.tab_playlists
import org.darknix.music.ui.resources.tagline
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeScreen(state: AppState) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(stringResource(Res.string.app_name), style = Type.title)
        Label(stringResource(Res.string.tagline), style = Type.detail, maxLines = 2, align = TextAlign.Center)
        SearchBar(state, Modifier.widthIn(max = 640.dp), isDefaultFocus = true)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(stringResource(Res.string.favorites), state::openFavorites, Modifier.rememberedFocus("favorites"))
            Button(stringResource(Res.string.recents), state::openRecents, Modifier.rememberedFocus("recents"))
            Button(
                stringResource(Res.string.tab_playlists),
                { state.openPlaylists() },
                Modifier.rememberedFocus("playlists"),
            )
            Button(stringResource(Res.string.settings), state::openSettings, Modifier.rememberedFocus("settings"))
        }
        Button(
            stringResource(Res.string.now_playing),
            state::openNowPlaying,
            Modifier.rememberedFocus("nowPlaying"),
        )
        NewVersionNotice(state.updates, align = TextAlign.Center)
    }
}

/** Champ de recherche et son bouton. */
@Composable
internal fun SearchBar(
    state: AppState,
    modifier: Modifier = Modifier,
    isDefaultFocus: Boolean = false,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        keyboard?.hide()
        state.search()
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextInput(
            text = state.query,
            hint = stringResource(Res.string.search_hint),
            imeAction = ImeAction.Search,
            onSubmit = submit,
            modifier = Modifier.weight(1f).rememberedFocus("search", isDefaultFocus),
        )
        Button(stringResource(Res.string.search), { submit() }, Modifier.rememberedFocus("searchButton"))
    }
}
