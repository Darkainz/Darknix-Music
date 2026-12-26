package org.darknix.music.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.favorites
import org.darknix.music.ui.resources.now_playing
import org.darknix.music.ui.resources.recents
import org.darknix.music.ui.resources.search
import org.darknix.music.ui.resources.settings
import org.darknix.music.ui.resources.tab_playlists
import org.jetbrains.compose.resources.stringResource

/**
 * Le menu latéral de la télé. Il ne prend jamais le focus de lui-même ; quand on y entre, c'est sur la
 * rubrique affichée.
 */
@Composable
internal fun TvMenu(
    state: AppState,
    controller: PlaybackController,
) {
    val active = state.section
    val requesters = remember { Section.entries.associateWith { FocusRequester() } }
    Column(
        Modifier
            .width(180.dp)
            .fillMaxHeight()
            .focusProperties { onEnter = { requesters.getValue(active).requestFocus() } }
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Label(stringResource(Res.string.app_name), Modifier.padding(bottom = 8.dp), Type.heading)
        Section.entries.forEach { section ->
            val title =
                when (section) {
                    Section.SEARCH -> Res.string.search
                    Section.FAVORITES -> Res.string.favorites
                    Section.RECENTS -> Res.string.recents
                    Section.PLAYLISTS -> Res.string.tab_playlists
                    Section.SETTINGS -> Res.string.settings
                }
            Button(
                stringResource(title),
                { state.openSection(section) },
                Modifier.fillMaxWidth().focusRequester(requesters.getValue(section)),
                selected = section == active,
            )
        }
        NowPlayingItem(state, controller)
    }
}

/** Il remplace la barre du bas : le titre en cours, ou la panne de lecture, y restent visibles. */
@Composable
private fun NowPlayingItem(
    state: AppState,
    controller: PlaybackController,
) {
    val playback by controller.state.collectAsState()
    Pressable(state::openNowPlaying, Modifier.fillMaxWidth().heightIn(min = 48.dp), color = Palette.surface) {
        // Centré comme les autres rubriques du menu.
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Label(stringResource(Res.string.now_playing))
            val track = playback.queue.current ?: return@Column
            val error = playback.error
            if (error == null) {
                Label(track.title, style = Type.detail)
            } else {
                Label(stringResource(error.label()), style = Type.detail, color = Palette.error, maxLines = 3)
            }
        }
    }
}
