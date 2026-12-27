package org.darknix.music

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.darknix.music.bibliotheque.openLibrary
import org.darknix.music.bibliotheque.openingLibrary
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.lecteur.QueuePlaybackController
import org.darknix.music.lecteur.VlcAudioEngine
import org.darknix.music.paroles.LrclibLyricsProvider
import org.darknix.music.source.GitHubReleases
import org.darknix.music.source.YouTubeMusicSource
import org.darknix.music.ui.App
import org.darknix.music.ui.AppState
import org.darknix.music.ui.FileSettingsStore
import org.darknix.music.ui.Preferences
import org.darknix.music.ui.recordHistory
import java.awt.Image
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO

fun main() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    // Journal de diagnostic : seulement avec -Ddarknix.diag=true.
    val diagnostics =
        if (System.getProperty("darknix.diag").toBoolean()) {
            Diagnostics { println("DarknixDiag $it") }
        } else {
            Diagnostics.NONE
        }
    val preferences = Preferences(FileSettingsStore(dataFile("settings.properties")))
    // Lue avant que l'interface n'applique la langue choisie.
    val source = YouTubeMusicSource(Locale.getDefault(), { preferences.quality }, diagnostics)
    val engine = VlcAudioEngine(diagnostics = diagnostics)
    val controller = QueuePlaybackController(engine, source, scope, diagnostics)
    val library = scope.openingLibrary { openLibrary(dataFile("library.db")) }
    scope.launch { recordHistory(controller.state, library) }
    val lyrics = LrclibLyricsProvider()
    val releases = GitHubReleases()
    val appState = AppState(source, scope, library, lyrics, preferences = preferences, releases = releases)
    application {
        Window(
            onCloseRequest = {
                scope.cancel()
                engine.close()
                source.close()
                lyrics.close()
                releases.close()
                exitApplication()
            },
            title = "Darknix Music",
            state = rememberWindowState(size = DpSize(1100.dp, 760.dp)),
            // Après l'élément actif : Échap ou Alt+Gauche reviennent en arrière.
            onKeyEvent = { event ->
                val isBack = event.key == Key.Escape || (event.isAltPressed && event.key == Key.DirectionLeft)
                isBack && event.type == KeyEventType.KeyDown && appState.back()
            },
        ) {
            // Plusieurs tailles : Windows prend la plus proche pour la barre de titre et la barre des tâches.
            LaunchedEffect(Unit) { window.iconImages = windowIcons() }
            App(appState, controller)
        }
    }
}

private fun windowIcons(): List<Image> =
    listOf(16, 32, 48, 256).mapNotNull { size ->
        object {}.javaClass.getResourceAsStream("/darknix-$size.png")?.use(ImageIO::read)
    }

/** Dans le dossier des données de l'utilisateur, à part de l'installation. */
private fun dataFile(name: String): File {
    val base = System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home")
    return File(File(base, "Darknix Music"), name)
}
