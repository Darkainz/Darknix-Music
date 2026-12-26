package org.darknix.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.paroles.LrclibLyricsProvider
import org.darknix.music.source.GitHubReleases
import org.darknix.music.ui.App
import org.darknix.music.ui.AppState

/** Un seul fournisseur par processus : son cache et l'attente qu'impose LRCLIB survivent à l'écran. */
private val processLyrics by lazy { LrclibLyricsProvider() }

private val processReleases by lazy { GitHubReleases() }

class MainActivity : ComponentActivity() {
    private var controller by mutableStateOf<PlaybackController?>(null)

    private var appState by mutableStateOf<AppState?>(null)
    private var isStarted = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                val service = binder as PlaybackService.LocalBinder
                controller = service.controller
                if (appState == null) {
                    appState =
                        AppState(
                            service.source,
                            scope,
                            service.library,
                            processLyrics,
                            LanPhoneKeyboard,
                            ProcessPreferences.get(this@MainActivity),
                            processReleases,
                        ).also { it.setForeground(isStarted) }
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                controller = null
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Lié pour toute la vie de l'écran : revenir à l'application ne fait pas clignoter l'interface.
        val intent = Intent(this, PlaybackService::class.java).setAction(PlaybackService.ACTION_LOCAL)
        bindService(intent, connection, Context.BIND_AUTO_CREATE)
        setContent {
            appState?.let { state -> BackHandler(enabled = state.canGoBack) { state.back() } }
            App(appState, controller)
        }
    }

    override fun onStart() {
        super.onStart()
        isStarted = true
        appState?.setForeground(true)
    }

    override fun onStop() {
        isStarted = false
        appState?.setForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        unbindService(connection)
        super.onDestroy()
    }
}
