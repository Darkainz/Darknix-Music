// Essai jetable Android / TV : télécharge un titre puis le joue en entier avec ExoPlayer.
package org.darknix.spike

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import fetchTrack
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var screen: TextView
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        screen = TextView(this).apply { textSize = 20f; setPadding(48, 48, 48, 48) }
        setContentView(screen)

        val videoId = intent.getStringExtra("videoId") ?: "dQw4w9WgXcQ"
        val file = File(cacheDir, "essai.audio")
        thread {
            try {
                runBlocking { fetchTrack(videoId, file, ::report) }
                handler.post { play(file) }
            } catch (e: Exception) {
                report("ÉCHEC: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    private fun play(file: File) {
        val exo = ExoPlayer.Builder(this).build().also { player = it }
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) report("FIN: titre joué jusqu'au bout")
            }

            override fun onPlayerError(error: PlaybackException) = report("ÉCHEC: ${error.errorCodeName}")
        })
        exo.setMediaItem(MediaItem.fromUri(file.toURI().toString()))
        exo.prepare()
        exo.play()
        progress()
    }

    private fun progress() {
        val exo = player ?: return
        report("lecture: ${exo.currentPosition / 1000}s / ${exo.duration / 1000}s")
        if (exo.playbackState != Player.STATE_ENDED) handler.postDelayed(::progress, 10_000)
    }

    private fun report(message: String) {
        Log.i("SPIKE", message)
        handler.post { screen.append(message + "\n") }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        super.onDestroy()
    }
}
