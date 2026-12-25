package org.darknix.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.MusicError
import org.darknix.music.lecteur.PlaybackState
import org.darknix.music.lecteur.PlaybackStatus
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.loading
import org.darknix.music.ui.resources.lyrics_waiting
import org.darknix.music.ui.resources.no_lyrics
import org.darknix.music.ui.resources.retry
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration

private const val RETRY_KEY = "lyricsRetry"
internal const val LYRICS_TAB_KEY = "tabLyrics"

/**
 * À placer tant que les paroles sont demandées, même hors de la partie visible : c'est lui qui les fait
 * chercher et, sur une télé, qui garde l'écran allumé pendant la lecture.
 */
@Composable
internal fun FollowLyrics(
    state: AppState,
    playback: PlaybackState,
) {
    val track = playback.queue.current ?: return
    val duration = playback.duration
    // Avant le début, la durée est celle de la piste, pas celle du flux : une autre vidéo peut la remplacer.
    val started =
        playback.status == PlaybackStatus.PLAYING ||
            (playback.status != PlaybackStatus.LOADING && playback.position > Duration.ZERO)
    if (started) {
        LaunchedEffect(track.id, duration?.inWholeSeconds) { state.lyrics.show(track.copy(duration = duration)) }
    }
    DisposableEffect(state) { onDispose { state.lyrics.stop() } }
    if (playback.status == PlaybackStatus.PLAYING && isTelevision()) KeepScreenOn()
}

/** Les paroles du titre en cours, ou la raison pour laquelle il n'y en a pas à l'écran. */
@Composable
internal fun LyricsPanel(
    state: AppState,
    playback: PlaybackState,
    modifier: Modifier,
) {
    val track = playback.queue.current ?: return
    val holder = state.lyrics
    Box(modifier) {
        if (holder.track?.id != track.id) {
            val loading = playback.status == PlaybackStatus.LOADING || playback.status == PlaybackStatus.PLAYING
            Message(stringResource(if (loading) Res.string.loading else Res.string.lyrics_waiting))
            return@Box
        }
        when (val lyrics = holder.state) {
            LoadState.Loading -> Message(stringResource(Res.string.loading))
            LoadState.Empty -> Message(stringResource(Res.string.no_lyrics))
            is LoadState.Error -> LyricsError(lyrics.error, holder::retry)
            is LoadState.Content -> LyricsLines(lyrics.value, playback.position)
        }
    }
}

/** La ligne chantée est mise en avant et reste dans la partie haute, sauts compris. */
@Composable
private fun LyricsLines(
    lyrics: Lyrics,
    position: Duration,
) {
    val current = lyrics.lineAt(position)
    val list = remember(lyrics) { LazyListState() }
    LaunchedEffect(list, current) {
        // La hauteur n'est connue qu'une fois la liste placée.
        withFrameNanos { }
        list.animateScrollToItem(current.coerceAtLeast(0), -list.layoutInfo.viewportSize.height / 3)
    }
    LazyColumn(Modifier.fillMaxSize(), state = list) {
        itemsIndexed(lyrics.lines) { index, line ->
            Label(
                line.text.ifEmpty { "♪" },
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                Type.heading,
                color = if (index == current) Palette.accent else Palette.textDim,
                maxLines = 4,
            )
        }
    }
}

/** Sans focus propre : la panne ne doit pas l'enlever au bouton qu'on est en train d'utiliser. */
@Composable
private fun LyricsError(
    error: MusicError,
    onRetry: () -> Unit,
) {
    val memory = LocalFocusMemory.current
    // Le bouton disparaît avec la panne : le focus revient à l'onglet.
    DisposableEffect(memory) { onDispose { if (memory.saved == RETRY_KEY) memory.moveTo(LYRICS_TAB_KEY) } }
    Column(Modifier.padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Label(stringResource(error.label()), color = Palette.error, maxLines = 4)
        Button(stringResource(Res.string.retry), onRetry, Modifier.rememberedFocus(RETRY_KEY))
    }
}
