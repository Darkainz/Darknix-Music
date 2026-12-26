package org.darknix.music.ui

import android.content.res.Configuration
import android.view.KeyEvent.FLAG_SOFT_KEYBOARD
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView

internal actual val keyboardOpensOnFocus: Boolean = false

@Composable
internal actual fun isTelevision(): Boolean =
    LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION

internal actual fun KeyEvent.isFromSoftKeyboard(): Boolean = nativeKeyEvent.flags and FLAG_SOFT_KEYBOARD != 0

@Composable
internal actual fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
