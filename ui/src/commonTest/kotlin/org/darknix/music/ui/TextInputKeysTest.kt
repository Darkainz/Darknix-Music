package org.darknix.music.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextInputKeysTest {
    private fun key(
        key: Key,
        television: Boolean = true,
        soft: Boolean = false,
        text: String = "abc",
        cursor: Int = 1,
    ) = fieldKey(key, television, soft, TextRange(cursor), text.length)

    @Test
    fun okOpensTheKeyboardWhateverTheRemoteSends() {
        assertEquals(FieldKey.OPEN_KEYBOARD, key(Key.DirectionCenter))
        assertEquals(FieldKey.OPEN_KEYBOARD, key(Key.Enter))
        assertEquals(FieldKey.OPEN_KEYBOARD, key(Key.NumPadEnter))
    }

    @Test
    fun enterSubmitsAwayFromATelevisionOrFromTheOnScreenKeyboard() {
        assertEquals(FieldKey.SUBMIT, key(Key.Enter, television = false))
        assertEquals(FieldKey.SUBMIT, key(Key.NumPadEnter, television = false))
        assertEquals(FieldKey.SUBMIT, key(Key.Enter, soft = true))
    }

    @Test
    fun upAndDownAlwaysLeaveTheField() {
        assertEquals(FieldKey.UP, key(Key.DirectionUp))
        assertEquals(FieldKey.DOWN, key(Key.DirectionDown, television = false))
    }

    @Test
    fun onATelevisionAFilledFieldIsLeftPastItsEnds() {
        assertEquals(FieldKey.LEFT, key(Key.DirectionLeft, cursor = 0))
        assertEquals(FieldKey.RIGHT, key(Key.DirectionRight, cursor = 3))
        assertNull(key(Key.DirectionLeft, cursor = 1))
        assertNull(key(Key.DirectionRight, cursor = 1))
        assertNull(fieldKey(Key.DirectionLeft, true, false, TextRange(0, 2), 3))
    }

    @Test
    fun elsewhereTheArrowsOnlyLeaveAnEmptyField() {
        assertNull(key(Key.DirectionLeft, television = false, cursor = 0))
        assertNull(key(Key.DirectionRight, television = false, cursor = 3))
        assertEquals(FieldKey.LEFT, key(Key.DirectionLeft, television = false, text = "", cursor = 0))
        assertEquals(FieldKey.RIGHT, key(Key.DirectionRight, television = false, text = "", cursor = 0))
    }
}
