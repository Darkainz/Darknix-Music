package org.darknix.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.Track
import org.darknix.music.paroles.LyricsProvider
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Le lecteur peut corriger la durée juste après le début : la demande attend ce court instant. */
private val SETTLING = 500.milliseconds

/** En deçà, la nouvelle durée désigne les mêmes paroles. */
private val SAME_DURATION = 2.seconds

/** Les paroles demandées en dernier. Rien n'est demandé sans appel à [show]. */
internal class LyricsHolder(
    private val provider: LyricsProvider,
    private val scope: CoroutineScope,
) {
    /** Le titre dont parle [state], avec sa durée jouée. */
    var track by mutableStateOf<Track?>(null)
        private set
    var state by mutableStateOf<LoadState<Lyrics>>(LoadState.Loading)
        private set
    private var job: Job? = null

    /** [played] porte la durée réellement jouée. Une panne est redemandée. */
    fun show(played: Track) {
        val known = track
        val answered = state is LoadState.Content || state == LoadState.Empty
        if (known != null && known.isHeardAs(played) && (answered || job?.isActive == true)) return
        track = played
        retry()
    }

    fun retry() {
        val asked = track ?: return
        job?.cancel()
        state = LoadState.Loading
        job =
            scope.launch {
                delay(SETTLING)
                state =
                    when (val outcome = safely { provider.find(asked) }) {
                        is Outcome.Failure -> LoadState.Error(outcome.error)
                        is Outcome.Success -> outcome.value?.let { LoadState.Content(it) } ?: LoadState.Empty
                    }
            }
    }

    /** Les paroles ne sont plus à l'écran : une demande en attente est abandonnée. */
    fun stop() {
        job?.cancel()
    }

    private fun Track.isHeardAs(other: Track): Boolean {
        if (id != other.id) return false
        val before = duration
        val now = other.duration
        return if (before == null || now == null) before == now else (before - now).absoluteValue <= SAME_DURATION
    }
}

/** La ligne chantée à [position] ; -1 avant la première. */
internal fun Lyrics.lineAt(position: Duration): Int = lines.indexOfLast { it.start <= position }
