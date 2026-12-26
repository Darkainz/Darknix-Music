package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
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
import org.darknix.music.ui.resources.back_10_short
import org.darknix.music.ui.resources.forward_10
import org.darknix.music.ui.resources.forward_10_short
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
private const val QUEUE_ROW = "queue:"
private val LYRICS_HEIGHT = 320.dp

/**
 * En large : lecteur à gauche, file à droite. Sinon, tout défile dans une seule colonne. La télé a sa
 * propre disposition ([TvNowPlaying]).
 */
@Composable
internal fun NowPlayingScreen(
    state: AppState,
    controller: PlaybackController,
    wide: Boolean,
) {
    val playback by controller.state.collectAsState()
    if (state.showLyrics) FollowLyrics(state, playback)
    val television = LocalTelevision.current
    Column(Modifier.fillMaxSize()) {
        // Sur la télé, la télécommande a sa touche « Retour » : la hauteur va au lecteur.
        if (!television || playback.queue.current == null) Header(state, stringResource(Res.string.now_playing))
        if (playback.queue.current == null) {
            Message(stringResource(Res.string.nothing_playing))
        } else if (television) {
            TvNowPlaying(state, playback, controller)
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
    currentModifier: Modifier = Modifier,
) {
    itemsIndexed(playback.queue.tracks, key = { index, track -> "$index:${track.id}" }) { index, track ->
        ListRow(
            title = track.title,
            detail = track.artistNames(),
            artworkUrl = track.artworkUrl,
            trailing = track.duration?.format().orEmpty(),
            highlighted = index == playback.queue.currentIndex,
            onClick = { controller.playAll(playback.queue.tracks, index) },
            modifier =
                (if (index == playback.queue.currentIndex) currentModifier else Modifier)
                    .rememberedFocus("$QUEUE_ROW$index"),
        )
    }
}

/** Le choix entre la file d'attente et les paroles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelTabs(
    state: AppState,
    queueModifier: Modifier = Modifier,
    lyricsModifier: Modifier = Modifier,
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            stringResource(Res.string.queue),
            { state.showLyrics = false },
            queueModifier.rememberedFocus("tabQueue"),
            selected = !state.showLyrics,
        )
        Button(
            stringResource(Res.string.lyrics),
            { state.showLyrics = true },
            lyricsModifier.rememberedFocus(LYRICS_TAB_KEY),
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

/** La file s'ouvre sur le titre en cours, sauf si une autre de ses lignes attend le focus. */
internal fun queueStartIndex(
    savedFocus: String?,
    currentIndex: Int?,
): Int =
    savedFocus
        ?.takeIf { it.startsWith(QUEUE_ROW) }
        ?.removePrefix(QUEUE_ROW)
        ?.toIntOrNull()
        ?: currentIndex?.coerceAtLeast(0)
        ?: 0

/**
 * La télé : lecteur à gauche sans rien à faire défiler, file ou paroles à droite. Depuis les commandes,
 * « Haut » mène à la barre de position puis à l'onglet « Paroles ».
 */
@Composable
private fun TvNowPlaying(
    state: AppState,
    playback: PlaybackState,
    controller: PlaybackController,
) {
    val queueTab = remember { FocusRequester() }
    val lyricsTab = remember { FocusRequester() }
    // Sinon « Droite », au bout d'une rangée du lecteur, remonterait au bouton « +10 s ».
    val rightToTabs = Modifier.focusProperties { right = if (state.showLyrics) lyricsTab else queueTab }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
            val upToTabs = Modifier.focusProperties { up = lyricsTab }
            TvPlayer(state, playback, controller, upToTabs, rightToTabs)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                // Venu du lecteur, le focus va à l'onglet choisi et non à la ligne d'en face.
                .focusProperties {
                    onEnter = {
                        if (requestedFocusDirection == FocusDirection.Right) {
                            (if (state.showLyrics) lyricsTab else queueTab).requestFocus()
                        }
                    }
                }.focusGroup(),
        ) {
            PanelTabs(state, Modifier.focusRequester(queueTab), Modifier.focusRequester(lyricsTab))
            val panel = Modifier.weight(1f).fillMaxWidth()
            if (state.showLyrics) {
                LyricsPanel(state, playback, panel)
            } else {
                TvQueue(playback, controller, panel)
            }
        }
    }
}

@Composable
private fun TvQueue(
    playback: PlaybackState,
    controller: PlaybackController,
    modifier: Modifier,
) {
    val memory = LocalFocusMemory.current
    val list = remember { LazyListState(queueStartIndex(memory.saved, playback.queue.currentIndex)) }
    val currentRow = remember { FocusRequester() }
    val currentIndex by rememberUpdatedState(playback.queue.currentIndex)
    LazyColumn(
        // Descendre depuis les onglets mène au titre en cours, s'il est à l'écran.
        modifier
            .focusProperties {
                onEnter = {
                    val shown = list.layoutInfo.visibleItemsInfo.any { it.index == currentIndex }
                    if (requestedFocusDirection == FocusDirection.Down && shown) currentRow.requestFocus()
                }
            }.focusGroup(),
        state = list,
    ) { queue(playback, controller, Modifier.focusRequester(currentRow)) }
}

/** Pochette à côté du titre et barre de position entre les sauts : tout tient sans défiler. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvPlayer(
    state: AppState,
    playback: PlaybackState,
    controller: PlaybackController,
    upToTabs: Modifier,
    rightToTabs: Modifier,
) {
    val track = playback.queue.current ?: return
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(track.artworkUrl, Modifier.size(120.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(track.title, style = Type.heading, maxLines = 2)
                Label(track.artistNames(), style = Type.detail)
                val error = playback.error
                Label(
                    stringResource(error?.label() ?: playback.status.label()),
                    style = Type.detail,
                    color = if (error == null) Palette.textDim else Palette.error,
                    maxLines = 2,
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Button(
                stringResource(Res.string.back_10_short),
                { controller.seekTo((playback.position - SEEK_STEP).coerceAtLeast(Duration.ZERO)) },
                upToTabs.rememberedFocus("back10"),
            )
            Box(Modifier.weight(1f).padding(top = 8.dp)) { SeekBar(playback, controller, upToTabs) }
            Button(
                stringResource(Res.string.forward_10_short),
                { controller.seekTo(playback.position + SEEK_STEP) },
                upToTabs.then(rightToTabs).rememberedFocus("forward10"),
            )
        }
        val paused = playback.status != PlaybackStatus.PLAYING && playback.status != PlaybackStatus.LOADING
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(stringResource(Res.string.previous), controller::previous, Modifier.rememberedFocus("previous"))
            Button(
                stringResource(if (paused) Res.string.resume else Res.string.pause),
                { if (paused) controller.resume() else controller.pause() },
                Modifier.rememberedFocus("playPause", isDefault = true),
            )
            Button(stringResource(Res.string.next), controller::next, rightToTabs.rememberedFocus("next"))
        }
        LibraryButtons(state, track, rightToTabs)
    }
}

/** Favori et ajout à une playlist ; rien tant que la bibliothèque ne peut pas servir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryButtons(
    state: AppState,
    track: Track,
    lastModifier: Modifier = Modifier,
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
            lastModifier.rememberedFocus("addToPlaylist"),
        )
    }
}

/** Gauche et droite avancent de 10 s ; au doigt ou à la souris, toucher ou glisser. */
@Composable
private fun SeekBar(
    playback: PlaybackState,
    controller: PlaybackController,
    modifier: Modifier = Modifier,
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
            modifier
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
