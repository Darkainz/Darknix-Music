package org.darknix.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.App

class MainActivity : ComponentActivity() {
    private var controller by mutableStateOf<PlaybackController?>(null)

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                controller = (binder as PlaybackService.LocalBinder).controller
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
        setContent { App(controller) }
    }

    override fun onDestroy() {
        unbindService(connection)
        super.onDestroy()
    }
}
