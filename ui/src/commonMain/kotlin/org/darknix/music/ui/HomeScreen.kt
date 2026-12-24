package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.now_playing
import org.darknix.music.ui.resources.search
import org.darknix.music.ui.resources.search_hint
import org.darknix.music.ui.resources.tagline
import org.jetbrains.compose.resources.stringResource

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
        Button(
            stringResource(Res.string.now_playing),
            state::openNowPlaying,
            Modifier.rememberedFocus("nowPlaying"),
        )
    }
}

/**
 * Champ de recherche. Les flèches en sortent toujours, pour ne pas enfermer la télécommande ;
 * gauche et droite déplacent d'abord le curseur.
 */
@Composable
internal fun SearchBar(
    state: AppState,
    modifier: Modifier = Modifier,
    isDefaultFocus: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val submit = {
        keyboard?.hide()
        state.search()
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(10.dp)
        val hint = stringResource(Res.string.search_hint)
        BasicTextField(
            value = state.queryText,
            onValueChange = { state.queryText = it.replace("\n", "") },
            singleLine = true,
            textStyle = Type.body,
            cursorBrush = SolidColor(Palette.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            modifier =
                Modifier
                    .weight(1f)
                    .rememberedFocus("search", isDefaultFocus)
                    .onFocusChanged { focused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        val direction =
                            when (event.key) {
                                Key.DirectionUp -> FocusDirection.Up
                                Key.DirectionDown -> FocusDirection.Down
                                // Champ vide : rien à parcourir avec le curseur.
                                Key.DirectionLeft -> FocusDirection.Left.takeIf { state.queryText.isEmpty() }
                                Key.DirectionRight -> FocusDirection.Right.takeIf { state.queryText.isEmpty() }
                                else -> null
                            }
                        when {
                            event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                                if (event.type == KeyEventType.KeyDown) submit()
                                true
                            }
                            direction != null -> {
                                if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
                                true
                            }
                            else -> false
                        }
                    },
            decorationBox = { field ->
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .background(Palette.surface, shape)
                        .border(3.dp, if (focused) Palette.focus else Palette.surfaceHigh, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.queryText.isEmpty()) Label(hint, color = Palette.textDim)
                    field()
                }
            },
        )
        Button(stringResource(Res.string.search), { submit() }, Modifier.rememberedFocus("searchButton"))
    }
}
