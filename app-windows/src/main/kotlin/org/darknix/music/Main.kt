package org.darknix.music

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.darknix.music.lecteur.QueuePlaybackController
import org.darknix.music.lecteur.VlcAudioEngine
import org.darknix.music.source.YouTubeMusicSource
import org.darknix.music.ui.App

fun main() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val source = YouTubeMusicSource()
    val engine = VlcAudioEngine()
    val controller = QueuePlaybackController(engine, source, scope)
    application {
        Window(
            onCloseRequest = {
                scope.cancel()
                engine.close()
                source.close()
                exitApplication()
            },
            title = "Darknix Music",
        ) {
            App(controller)
        }
    }
}
