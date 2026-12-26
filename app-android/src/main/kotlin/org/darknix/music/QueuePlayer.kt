package org.darknix.music

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.lecteur.PlaybackStatus
import org.darknix.music.lecteur.toMediaMetadata
import kotlin.time.Duration.Companion.milliseconds

/**
 * Le lecteur vu par la session média (notification, touches, télécommande) : il ne joue qu'un titre
 * à la fois, la file appartient au contrôleur, à qui toutes les commandes sont confiées.
 */
@OptIn(UnstableApi::class)
internal class QueuePlayer(
    player: Player,
    private val controller: PlaybackController,
) : ForwardingSimpleBasePlayer(player) {
    fun refresh() = invalidateState()

    override fun getState(): State {
        val state = super.getState()
        val commands =
            state.availableCommands
                .buildUpon()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    // Avance et retour rapides de la télécommande.
                    Player.COMMAND_SEEK_BACK,
                    Player.COMMAND_SEEK_FORWARD,
                )
                // Sinon transmises au lecteur sans passer par le contrôleur.
                .removeAll(
                    Player.COMMAND_SET_MEDIA_ITEM,
                    Player.COMMAND_CHANGE_MEDIA_ITEMS,
                    Player.COMMAND_SET_REPEAT_MODE,
                    Player.COMMAND_SET_SHUFFLE_MODE,
                ).build()
        val builder =
            state
                .buildUpon()
                .setAvailableCommands(commands)
                // Les mêmes sauts qu'à l'écran.
                .setSeekBackIncrementMs(SEEK_STEP_MS)
                .setSeekForwardIncrementMs(SEEK_STEP_MS)
        val playback = controller.state.value
        val track = playback.queue.current
        // Entre deux titres, le temps d'obtenir le flux, le lecteur est à l'arrêt : sans cela le
        // service quitterait le premier plan en pleine lecture.
        if (track != null && playback.status == PlaybackStatus.LOADING && state.playbackState == Player.STATE_IDLE) {
            val item =
                MediaItem
                    .Builder()
                    .setMediaId(track.id)
                    .setMediaMetadata(track.toMediaMetadata())
                    .build()
            builder
                .setPlaylist(listOf(MediaItemData.Builder(track.id).setMediaItem(item).build()))
                .setCurrentMediaItemIndex(0)
                .setContentPositionMs(0)
                .setPlayerError(null)
                .setPlaybackState(Player.STATE_BUFFERING)
                .setPlayWhenReady(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        }
        return builder.build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) controller.resume() else controller.pause()
        return done()
    }

    override fun handlePrepare(): ListenableFuture<*> = done()

    override fun handleStop(): ListenableFuture<*> {
        controller.stop()
        return done()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int,
    ): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> controller.next()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> controller.previous()
            else -> if (positionMs != C.TIME_UNSET) controller.seekTo(positionMs.milliseconds)
        }
        return done()
    }

    private fun done(): ListenableFuture<*> = Futures.immediateVoidFuture()

    private companion object {
        const val SEEK_STEP_MS = 10_000L
    }
}
