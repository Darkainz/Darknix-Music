package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.darknix.music.domaine.MusicError
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.loading
import org.darknix.music.ui.resources.retry
import org.jetbrains.compose.resources.stringResource

internal val LocalFocusMemory = compositionLocalOf { FocusMemory() }

/** Élément dont le focus est mémorisé, et rendu au retour sur l'écran. */
@Composable
internal fun Modifier.rememberedFocus(
    key: String,
    isDefault: Boolean = false,
): Modifier {
    val memory = LocalFocusMemory.current
    val requester = remember { FocusRequester() }
    if (memory.wants(key, isDefault)) RequestFocus(requester)
    DisposableEffect(memory, requester) { onDispose { if (memory.holder === requester) memory.holder = null } }
    return focusRequester(requester).onFocusChanged {
        if (it.isFocused) {
            memory.focused(key)
            memory.holder = requester
        }
    }
}

/** Focus d'attente (chargement, page vide) : il n'est pas mémorisé, le contenu le reprendra. */
@Composable
internal fun Modifier.provisionalFocus(): Modifier {
    val memory = LocalFocusMemory.current
    val requester = remember { FocusRequester() }
    if (memory.armed && memory.saved == null) RequestFocus(requester)
    return focusRequester(requester)
}

@Composable
private fun RequestFocus(requester: FocusRequester) {
    val television = LocalTelevision.current
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(requester) {
        // L'élément doit être placé avant de pouvoir prendre le focus.
        withFrameNanos { }
        // En mode tactile, seul un champ de saisie prend le focus. Les touches consommées par le
        // clavier à l'écran ne font pas sortir de ce mode : sur une télé, on en sort nous-mêmes.
        if (television) inputMode.requestInputMode(InputMode.Keyboard)
        requester.requestFocus()
    }
}

/** Surface activable au doigt, à la souris, au clavier et à la télécommande ; le focus se voit toujours. */
@Composable
internal fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    color: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val fill =
        when {
            selected -> Palette.accent
            focused || pressed || hovered -> Palette.surfaceHigh
            else -> color
        }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier =
            modifier
                .background(fill, shape)
                .border(3.dp, if (focused) Palette.focus else Color.Transparent, shape)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
        propagateMinConstraints = true,
    ) { content() }
}

@Composable
internal fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    Pressable(onClick, modifier.heightIn(min = 48.dp), selected, Palette.surface) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Label(text, color = if (selected) Palette.onAccent else Palette.text)
        }
    }
}

/** Ligne d'une liste : pochette, titre, précision. */
@Composable
internal fun ListRow(
    title: String,
    detail: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    trailing: String = "",
) {
    Pressable(onClick, modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(artworkUrl, Modifier.size(56.dp))
            Column(Modifier.weight(1f)) {
                Label(title, color = if (highlighted) Palette.accent else Palette.text)
                if (detail.isNotEmpty()) Label(detail, style = Type.detail)
            }
            if (trailing.isNotEmpty()) Label(trailing, style = Type.detail)
        }
    }
}

/** Chargement, panne avec « Réessayer », page vide, ou [content]. */
@Composable
internal fun <T> LoadContent(
    state: LoadState<T>,
    emptyText: String,
    onRetry: () -> Unit,
    content: @Composable (T) -> Unit,
) {
    val memory = LocalFocusMemory.current
    when (state) {
        LoadState.Loading -> Message(stringResource(Res.string.loading))
        LoadState.Empty -> Message(emptyText)
        is LoadState.Error ->
            ErrorMessage(state.error) {
                // Le bouton va disparaître : le focus est à redonner.
                memory.reset()
                onRetry()
            }
        is LoadState.Content -> content(state.value)
    }
}

@Composable
internal fun Message(text: String) {
    Label(text, Modifier.padding(vertical = 24.dp), maxLines = 4)
}

@Composable
private fun ErrorMessage(
    error: MusicError,
    onRetry: () -> Unit,
) {
    Column(Modifier.padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Label(stringResource(error.label()), color = Palette.error, maxLines = 4)
        // Un focus neuf : la panne remplace le chargement, où rien n'a été mémorisé.
        CompositionLocalProvider(LocalFocusMemory provides remember { FocusMemory() }) {
            Button(stringResource(Res.string.retry), onRetry, Modifier.rememberedFocus("retry", isDefault = true))
        }
    }
}
