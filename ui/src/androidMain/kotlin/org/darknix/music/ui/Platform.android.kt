package org.darknix.music.ui

import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.view.KeyEvent.FLAG_SOFT_KEYBOARD
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import java.util.Locale

internal actual val keyboardOpensOnFocus: Boolean = false

@Composable
internal actual fun isTelevision(): Boolean =
    LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION

internal actual fun KeyEvent.isFromSoftKeyboard(): Boolean = nativeKeyEvent.flags and FLAG_SOFT_KEYBOARD != 0

/** Vrai une fois la langue du système remplacée. */
private var languageOverridden = false

@Composable
internal actual fun ApplyLanguage(language: AppLanguage) {
    // Android remet la locale du système à chaque changement de configuration : lue pour être rappelé.
    LocalConfiguration.current
    val tag = language.tag
    if (tag != null) {
        LocaleList.setDefault(LocaleList(Locale.forLanguageTag(tag)))
        languageOverridden = true
    } else if (languageOverridden) {
        LocaleList.setDefault(Resources.getSystem().configuration.locales)
        languageOverridden = false
    }
}

@Composable
internal actual fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
