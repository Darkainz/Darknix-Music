package org.darknix.music

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import org.darknix.music.ui.App

fun main() =
    application {
        Window(onCloseRequest = ::exitApplication, title = "Darknix Music") {
            App()
        }
    }
