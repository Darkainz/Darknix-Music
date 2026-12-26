package org.darknix.music

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.darknix.music.bibliotheque.LibraryState
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.lecteur.Media3AudioEngine
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.lecteur.PlaybackStatus
import org.darknix.music.lecteur.QueuePlaybackController
import org.darknix.music.source.MusicSource
import org.darknix.music.source.YouTubeMusicSource
import org.darknix.music.ui.recordHistory
import kotlin.time.Duration.Companion.minutes

/** Possède le moteur et le contrôleur : la lecture continue quand l'application n'est plus à l'écran. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Journal « DarknixDiag », dans les seules versions de débogage. */
    private val diagnostics by lazy {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Diagnostics { Log.d(DIAGNOSTIC_TAG, it) }
        } else {
            Diagnostics.NONE
        }
    }

    private val source by lazy {
        val preferences = ProcessPreferences.get(this)
        YouTubeMusicSource(
            // Celle de l'appareil : la langue choisie pour l'interface n'y change rien.
            systemLocale = Resources.getSystem().configuration.locales[0],
            quality = { preferences.quality },
            diagnostics = diagnostics,
        )
    }
    private lateinit var engine: Media3AudioEngine
    private lateinit var controller: PlaybackController
    private lateinit var session: MediaSession
    private lateinit var library: StateFlow<LibraryState>

    /** Accès direct de l'interface, dans le même processus. */
    inner class LocalBinder : Binder() {
        val controller: PlaybackController
            get() = this@PlaybackService.controller

        val source: MusicSource
            get() = this@PlaybackService.source

        val library: StateFlow<LibraryState>
            get() = this@PlaybackService.library
    }

    override fun onCreate() {
        super.onCreate()
        engine = Media3AudioEngine(this, scope, diagnostics)
        controller = QueuePlaybackController(engine, source, scope, diagnostics)
        val sessionPlayer = QueuePlayer(engine.player, controller)
        val openApp =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
        session = MediaSession.Builder(this, sessionPlayer).setSessionActivity(openApp).build()
        addSession(session)
        scope.launch {
            controller.state
                .map { it.status to it.queue.current?.id }
                .distinctUntilChanged()
                .collect { sessionPlayer.refresh() }
        }
        holdLocksWhileLoading()
        library = ProcessLibrary.get(this)
        // Ici et non dans l'écran : les titres écoutés écran éteint comptent aussi.
        scope.launch { recordHistory(controller.state, library) }
    }

    /**
     * Pendant l'obtention d'un flux ou l'attente d'un réessai, le lecteur est à l'arrêt et ne tient
     * aucun verrou : écran éteint, l'appareil s'endormirait. Le délai borne un chargement sans fin.
     */
    private fun holdLocksWhileLoading() {
        val wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, LOCK_TAG)
                .apply { setReferenceCounted(false) }

        // HIGH_PERF est le mode que Media3 utilise lui-même.
        @Suppress("DEPRECATION")
        val wifiLock =
            applicationContext
                .getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, LOCK_TAG)
                ?.apply { setReferenceCounted(false) }
        scope.launch {
            controller.state
                .map { (it.status == PlaybackStatus.LOADING) to it.queue.current?.id }
                .distinctUntilChanged()
                .collectLatest { (loading, _) ->
                    if (!loading) return@collectLatest
                    wakeLock.acquire(LOCK_TIMEOUT.inWholeMilliseconds)
                    wifiLock?.acquire()
                    try {
                        delay(LOCK_TIMEOUT)
                    } finally {
                        if (wakeLock.isHeld) wakeLock.release()
                        if (wifiLock?.isHeld == true) wifiLock.release()
                    }
                }
        }
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action ==
            ACTION_LOCAL
        ) {
            LocalBinder()
        } else {
            super.onBind(intent)
        }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onDestroy() {
        scope.cancel()
        session.release()
        engine.release()
        source.close()
        super.onDestroy()
    }

    companion object {
        const val ACTION_LOCAL = "org.darknix.music.LOCAL_PLAYBACK"
        private const val DIAGNOSTIC_TAG = "DarknixDiag"
        private const val LOCK_TAG = "darknix:loading"
        private val LOCK_TIMEOUT = 2.minutes
    }
}
