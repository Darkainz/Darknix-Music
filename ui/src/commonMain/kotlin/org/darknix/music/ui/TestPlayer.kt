package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Track
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.lecteur.PlaybackStatus
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.error_no_network
import org.darknix.music.ui.resources.error_not_implemented
import org.darknix.music.ui.resources.error_player_unavailable
import org.darknix.music.ui.resources.error_source_failure
import org.darknix.music.ui.resources.error_stream_refused
import org.darknix.music.ui.resources.error_too_many_failures
import org.darknix.music.ui.resources.next
import org.darknix.music.ui.resources.pause
import org.darknix.music.ui.resources.play_all
import org.darknix.music.ui.resources.previous
import org.darknix.music.ui.resources.resume
import org.darknix.music.ui.resources.seek_forward
import org.darknix.music.ui.resources.status_ended
import org.darknix.music.ui.resources.status_failed
import org.darknix.music.ui.resources.status_idle
import org.darknix.music.ui.resources.status_loading
import org.darknix.music.ui.resources.status_paused
import org.darknix.music.ui.resources.status_playing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// PROVISOIRE (étape 2) : essai de la lecture avec trois titres fixes. La recherche le remplace à l'étape 3.
private val testTracks =
    listOf(
        testTrack("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley"),
        testTrack("kJQP7kiw5Fk", "Despacito", "Luis Fonsi"),
        testTrack("fJ9rUzIMcZQ", "Bohemian Rhapsody", "Queen"),
    )

private fun testTrack(
    id: String,
    title: String,
    artist: String,
) = Track(id, title, listOf(Artist(id = null, name = artist)))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TestPlayer(controller: PlaybackController) {
    val state by controller.state.collectAsState()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    val track = state.queue.current
    Line(track?.let { "${it.title} · ${it.artists.joinToString { artist -> artist.name }}" } ?: "")
    Line(stringResource(state.status.label()))
    Line("${state.position.format()} / ${state.duration?.format() ?: "-:--"}")
    Line(state.error?.let { stringResource(it.label()) } ?: "", Color(0xFFFF6B6B))
    FlowRow(
        modifier = Modifier.padding(horizontal = 48.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Action(Res.string.play_all, Modifier.focusRequester(first)) { controller.playAll(testTracks) }
        Action(Res.string.previous) { controller.previous() }
        val paused = state.status == PlaybackStatus.PAUSED || state.status == PlaybackStatus.FAILED
        Action(if (paused) Res.string.resume else Res.string.pause) {
            if (paused) controller.resume() else controller.pause()
        }
        Action(Res.string.next) { controller.next() }
        Action(Res.string.seek_forward) { controller.seekTo(state.position + 30.seconds) }
    }
}

@Composable
private fun Line(
    text: String,
    color: Color = Color.White,
) = BasicText(text, style = TextStyle(color = color, fontSize = 20.sp))

/** Bouton utilisable au clavier et à la télécommande : le focus se voit. */
@Composable
private fun Action(
    label: StringResource,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    BasicText(
        stringResource(label),
        style = TextStyle(color = if (focused) Color.Black else Color.White, fontSize = 18.sp),
        modifier =
            modifier
                .background(if (focused) Color.White else Color.DarkGray)
                .border(2.dp, if (focused) Color.Yellow else Color.Transparent)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private fun Duration.format(): String = "$inWholeMinutes:${(inWholeSeconds % 60).toString().padStart(2, '0')}"

private fun PlaybackStatus.label() =
    when (this) {
        PlaybackStatus.IDLE -> Res.string.status_idle
        PlaybackStatus.LOADING -> Res.string.status_loading
        PlaybackStatus.PLAYING -> Res.string.status_playing
        PlaybackStatus.PAUSED -> Res.string.status_paused
        PlaybackStatus.ENDED -> Res.string.status_ended
        PlaybackStatus.FAILED -> Res.string.status_failed
    }

private fun MusicError.label() =
    when (this) {
        MusicError.NO_NETWORK -> Res.string.error_no_network
        MusicError.STREAM_REFUSED -> Res.string.error_stream_refused
        MusicError.SOURCE_FAILURE -> Res.string.error_source_failure
        MusicError.TOO_MANY_FAILURES -> Res.string.error_too_many_failures
        MusicError.NOT_IMPLEMENTED -> Res.string.error_not_implemented
        MusicError.PLAYER_UNAVAILABLE -> Res.string.error_player_unavailable
    }
