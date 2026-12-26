package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** Ce qu'une touche fait dans un champ ; les autres lui sont laissées. */
internal enum class FieldKey { OPEN_KEYBOARD, SUBMIT, UP, DOWN, LEFT, RIGHT }

internal fun fieldKey(
    key: Key,
    television: Boolean,
    fromSoftKeyboard: Boolean,
    selection: TextRange,
    length: Int,
): FieldKey? {
    // Sur une télé, le curseur arrivé au bout laisse sortir ; ailleurs, seul un champ vide le fait.
    fun leavesAt(end: Int) = length == 0 || (television && selection.collapsed && selection.start == end)
    return when (key) {
        Key.DirectionCenter -> FieldKey.OPEN_KEYBOARD
        // Des télécommandes envoient « Entrée » pour OK ; le clavier à l'écran, lui, valide avec.
        Key.Enter, Key.NumPadEnter ->
            if (television && !fromSoftKeyboard) FieldKey.OPEN_KEYBOARD else FieldKey.SUBMIT
        Key.DirectionUp -> FieldKey.UP
        Key.DirectionDown -> FieldKey.DOWN
        Key.DirectionLeft -> FieldKey.LEFT.takeIf { leavesAt(0) }
        Key.DirectionRight -> FieldKey.RIGHT.takeIf { leavesAt(length) }
        else -> null
    }
}

/**
 * Champ de saisie d'une ligne. Les flèches en sortent toujours, pour ne pas enfermer la télécommande ;
 * gauche et droite déplacent d'abord le curseur (sur une télé, elles sortent aussi à ses extrémités).
 */
@Composable
internal fun TextInput(
    text: TextFieldState,
    hint: String,
    imeAction: ImeAction,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val television = LocalTelevision.current
    var focused by remember { mutableStateOf(false) }
    // Vrai après OK sur la télécommande : le clavier à l'écran est alors demandé.
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(editing) {
        if (editing) {
            // La saisie doit d'abord être ouverte, à la recomposition, pour que la demande porte.
            withFrameNanos { }
            keyboard?.show()
        }
    }
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        state = text,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = Type.body,
        cursorBrush = SolidColor(Palette.accent),
        keyboardOptions =
            KeyboardOptions(
                imeAction = imeAction,
                showKeyboardOnFocus = editing || keyboardOpensOnFocus,
            ),
        onKeyboardAction = { onSubmit() },
        modifier =
            modifier
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) editing = false
                }.onPreviewKeyEvent { event ->
                    val action =
                        fieldKey(
                            event.key,
                            television,
                            event.isFromSoftKeyboard(),
                            text.selection,
                            text.text.length,
                        ) ?: return@onPreviewKeyEvent false
                    val down = event.type == KeyEventType.KeyDown
                    when (action) {
                        // Au relâchement : le clavier ne doit pas recevoir la fin de cet appui.
                        FieldKey.OPEN_KEYBOARD ->
                            if (event.type == KeyEventType.KeyUp) {
                                editing = true
                                keyboard?.show()
                            }
                        FieldKey.SUBMIT -> if (down) onSubmit()
                        FieldKey.UP -> if (down) focusManager.moveFocus(FocusDirection.Up)
                        FieldKey.DOWN -> if (down) focusManager.moveFocus(FocusDirection.Down)
                        FieldKey.LEFT -> if (down) focusManager.moveFocus(FocusDirection.Left)
                        FieldKey.RIGHT -> if (down) focusManager.moveFocus(FocusDirection.Right)
                    }
                    true
                },
        decorator = { field ->
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .background(Palette.surface, shape)
                    .border(3.dp, if (focused) Palette.focus else Palette.surfaceHigh, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.text.isEmpty()) Label(hint, color = Palette.textDim)
                field()
            }
        },
    )
}
