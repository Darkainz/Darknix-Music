package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.darknix.music.domaine.Track
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.lecteur.PlaybackState
import org.darknix.music.lecteur.PlaybackStatus
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.add_to_favorites
import org.darknix.music.ui.resources.add_to_playlist
import org.darknix.music.ui.resources.back_10
import org.darknix.music.ui.resources.forward_10
import org.darknix.music.ui.resources.lyrics
import org.darknix.music.ui.resources.next
import org.darknix.music.ui.resources.nothing_playing
import org.darknix.music.ui.resources.now_playing
import org.darknix.music.ui.resources.pause
import org.darknix.music.ui.resources.previous
import org.darknix.music.ui.resources.queue
import org.darknix.music.ui.resources.remove_from_favorites
import org.darknix.music.ui.resources.resume
import org.darknix.music.ui.resources.seek_bar
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val SEEK_STEP = 10.seconds
private val LYRICS_HEIGHT = 320.dp

/** En large : lecteur à gauche, file à droite. Sinon, tout défile dans une seule colonne. */
@Composable
internal fun NowPlayingScreen(
    state: AppState,
    controller: PlaybackController,
    wide: Boolean,
) {
    val playback by controller.state.collectAsState()
    if (state.showLyrics) FollowLyrics(state, playback)
    Column(Modifier.fillMaxSize()) {
        Header(state, stringResource(Res.string.now_playing))
        if (playback.queue.current == null) {
            Message(stringResource(Res.string.nothing_playing))
        } else if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Player(state, playback, controller, artworkWidth = 150)
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PanelTabs(state)
                    val panel = Modifier.weight(1f).fillMaxWidth()
                    if (state.showLyrics) {
                        LyricsPanel(state, playback, panel)
                    } else {
                        LazyColumn(panel, state = rememberLazyListState()) { queue(playback, controller) }
                    }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = rememberLazyListState(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Avec les paroles, une pochette plus petite leur laisse de la place.
                item(key = "player") {
                    Player(state, playback, controller, artworkWidth = if (state.showLyrics) 150 else 280)
                }
                item(key = "tabs") { PanelTabs(state) }
                if (state.showLyrics) {
                    item(key = "lyrics") { LyricsPanel(state, playback, Modifier.fillMaxWidth().height(LYRICS_HEIGHT)) }
                } else {
                    queue(playback, controller)
                }
            }
        }
    }
}

private fun LazyListScope.queue(
    playback: PlaybackState,
    controller: PlaybackController,
) {
    itemsIndexed(playback.queue.tracks, key = { index, track -> "$index:${track.id}" }) { index, track ->
        ListRow(
            title = track.title,
            detail = track.artistNames(),
            artworkUrl = track.artworkUrl,
            trailing = track.duration?.format().orEmpty(),
            highlighted = index == playback.queue.currentIndex,
            onClick = { controller.playAll(playback.queue.tracks, index) },
            modifier = Modifier.rememberedFocus("queue:$index"),
        )
    }
}

/** Le choix entre la file d'attente et les paroles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelTabs(state: AppState) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            stringResource(Res.string.queue),
            { state.showLyrics = false },
            Modifier.rememberedFocus("tabQueue"),
            selected = !state.showLyrics,
        )
        Button(
            stringResource(Res.string.lyrics),
            { state.showLyrics = true },
            Modifier.rememberedFocus(LYRICS_TAB_KEY),
            selected = state.showLyrics,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Player(
    state: AppState,
    playback: PlaybackState,
    controller: PlaybackController,
    artworkWidth: Int,
) {
    val track = playback.queue.current ?: return
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(track.artworkUrl, Modifier.widthIn(max = artworkWidth.dp).fillMaxWidth().aspectRatio(1f))
        Label(track.title, style = Type.heading, maxLines = 2, align = TextAlign.Center)
        Label(track.artistNames(), style = Type.detail)
        // La panne prend la place de l'état : les commandes restent à l'écran sur la télé.
        val error = playback.error
        Label(
            stringResource(error?.label() ?: playback.status.label()),
            style = Type.detail,
            color = if (error == null) Palette.textDim else Palette.error,
            maxLines = 2,
            align = TextAlign.Center,
        )
        SeekBar(playback, controller)
        val paused = playback.status != PlaybackStatus.PLAYING && playback.status != PlaybackStatus.LOADING
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(stringResource(Res.string.previous), controller::previous, Modifier.rememberedFocus("previous"))
            Button(
                stringResource(if (paused) Res.string.resume else Res.string.pause),
                { if (paused) controller.resume() else controller.pause() },
                Modifier.rememberedFocus("playPause", isDefault = true),
            )
            Button(stringResource(Res.string.next), controller::next, Modifier.rememberedFocus("next"))
            Button(
                stringResource(Res.string.back_10),
                { controller.seekTo((playback.position - SEEK_STEP).coerceAtLeast(Duration.ZERO)) },
                Modifier.rememberedFocus("back10"),
            )
            Button(
                stringResource(Res.string.forward_10),
                { controller.seekTo(playback.position + SEEK_STEP) },
                Modifier.rememberedFocus("forward10"),
            )
        }
        LibraryButtons(state, track)
    }
}

/** Favori et ajout à une playlist ; rien tant que la bibliothèque ne peut pas servir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryButtons(
    state: AppState,
    track: Track,
) {
    val favorites by remember(state) { state.favoriteIds() }.collectAsState(null)
    val known = favorites ?: return
    val favorite = track.id in known
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            stringResource(if (favorite) Res.string.remove_from_favorites else Res.string.add_to_favorites),
            { state.setFavorite(track, !favorite) },
            Modifier.rememberedFocus("favorite"),
        )
        Button(
            stringResource(Res.string.add_to_playlist),
            { state.openPlaylists(adding = track) },
            Modifier.rememberedFocus("addToPlaylist"),
        )
    }
}

/** Gauche et droite avancent de 10 s ; au doigt ou à la souris, toucher ou glisser. */
@Composable
private fun SeekBar(
    playback: PlaybackState,
    controller: PlaybackController,
) {
    val duration = playback.duration?.takeIf { it > Duration.ZERO }
    // Position visée, affichée le temps que le lecteur la rejoigne ; les appuis répétés s'y cumulent.
    // Aussi la clé des gestes : sans elle, ils garderaient la cible du titre précédent.
    val track = playback.queue.currentIndex to playback.queue.current?.id
    var target by remember(track) { mutableStateOf<Duration?>(null) }
    // Un geste coupé par un changement de titre ne signale ni fin ni annulation.
    var dragging by remember(track) { mutableStateOf(false) }
    LaunchedEffect(target, dragging) {
        if (target != null && !dragging) {
            delay(1.seconds)
            target = null
        }
    }
    val position = target ?: playback.position
    val fraction = if (duration == null) 0f else (position / duration).toFloat().coerceIn(0f, 1f)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val description = stringResource(Res.string.seek_bar)
    val length by rememberUpdatedState(duration)

    fun seek(to: Duration) {
        val bounded = to.coerceIn(Duration.ZERO, length ?: return)
        target = bounded
        controller.seekTo(bounded)
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .border(3.dp, if (focused) Palette.focus else Color.Transparent, RoundedCornerShape(10.dp))
                .rememberedFocus("seek")
                .semantics { contentDescription = description }
                .onKeyEvent { event ->
                    val step =
                        when (event.key) {
                            Key.DirectionLeft -> -SEEK_STEP
                            Key.DirectionRight -> SEEK_STEP
                            else -> return@onKeyEvent false
                        }
                    if (event.type == KeyEventType.KeyDown) seek((target ?: playback.position) + step)
                    true
                }.focusable(interactionSource = interaction)
                .pointerInput(controller, track) {
                    detectTapGestures { offset -> length?.let { seek(it * (offset.x / size.width).toDouble()) } }
                }.pointerInput(controller, track) {
                    // La position n'est demandée qu'au lâcher : chaque déplacement relancerait le réseau.
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            target?.let(::seek)
                        },
                        onDragCancel = { dragging = false },
                    ) { change, _ ->
                        length?.let {
                            target = it * (change.position.x / size.width).toDouble().coerceIn(0.0, 1.0)
                        }
                    }
                }.padding(horizontal = 10.dp, vertical = 12.dp),
        ) {
            Box(Modifier.fillMaxSize().background(Palette.surfaceHigh, RoundedCornerShape(4.dp))) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(Palette.accent, RoundedCornerShape(4.dp)),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(position.format(), style = Type.detail)
            Label(duration?.format() ?: "-:--", style = Type.detail)
        }
    }
}
