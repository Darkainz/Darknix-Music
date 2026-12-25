package org.darknix.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.SearchResults
import org.darknix.music.source.MusicSource

/** État d'un chargement. « Aucun résultat » ([Empty]) n'est pas une panne ([Error], avec « Réessayer »). */
internal sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data object Empty : LoadState<Nothing>

    data class Content<out T>(
        val value: T,
    ) : LoadState<T>

    data class Error(
        val error: MusicError,
    ) : LoadState<Nothing>
}

/** Une page chargée dès sa création. */
internal class PageHolder<T>(
    private val scope: CoroutineScope,
    private val isEmpty: (T) -> Boolean,
    private val load: suspend () -> Outcome<T>,
) {
    var state by mutableStateOf<LoadState<T>>(LoadState.Loading)
        private set
    private var job: Job? = null

    init {
        retry()
    }

    fun retry() {
        job?.cancel()
        state = LoadState.Loading
        job = scope.launch { state = safely(load).toLoadState(isEmpty) }
    }
}

/** Une recherche et les pages suivantes de ses titres. */
internal class SearchHolder(
    private val source: MusicSource,
    private val scope: CoroutineScope,
) {
    var query by mutableStateOf("")
        private set
    var state by mutableStateOf<LoadState<SearchResults>>(LoadState.Loading)
        private set
    var loadingMore by mutableStateOf(false)
        private set

    /** Échec de la page suivante : les titres déjà là restent affichés. */
    var moreError by mutableStateOf<MusicError?>(null)
        private set

    private var job: Job? = null
    private var moreJob: Job? = null

    fun submit(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        query = trimmed
        retry()
    }

    fun retry() {
        job?.cancel()
        moreJob?.cancel()
        loadingMore = false
        moreError = null
        state = LoadState.Loading
        val asked = query
        job = scope.launch { state = safely { source.search(asked) }.toLoadState { it.isEmpty() } }
    }

    /** [onAppended] reçoit l'identifiant du premier titre ajouté, ou du dernier titre si rien n'est nouveau. */
    fun loadMore(onAppended: (String?) -> Unit = {}) {
        val results = (state as? LoadState.Content)?.value ?: return
        val token = results.continuation ?: return
        if (loadingMore) return
        loadingMore = true
        moreError = null
        moreJob =
            scope.launch {
                when (val page = safely { source.searchMore(token) }) {
                    is Outcome.Failure -> moreError = page.error
                    is Outcome.Success -> {
                        val known = results.tracks.mapTo(mutableSetOf()) { it.id }
                        val added = page.value.tracks.filter { known.add(it.id) }
                        state =
                            LoadState.Content(
                                results.copy(
                                    tracks = results.tracks + added,
                                    // Un jeton répété tournerait en rond.
                                    continuation = page.value.continuation?.takeIf { it != token },
                                ),
                            )
                        onAppended((added.firstOrNull() ?: results.tracks.lastOrNull())?.id)
                    }
                }
                loadingMore = false
            }
    }
}

private fun SearchResults.isEmpty() =
    tracks.isEmpty() &&
        albums.isEmpty() &&
        artists.isEmpty() &&
        playlists.isEmpty() &&
        continuation == null &&
        catalogError == null &&
        albumsError == null

private fun <T> Outcome<T>.toLoadState(isEmpty: (T) -> Boolean): LoadState<T> =
    when (this) {
        is Outcome.Failure -> LoadState.Error(error)
        is Outcome.Success -> if (isEmpty(value)) LoadState.Empty else LoadState.Content(value)
    }

/** Le message d'une exception peut contenir une URL signée : il n'est jamais repris. */
internal suspend fun <T> safely(call: suspend () -> Outcome<T>): Outcome<T> =
    try {
        call()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        Outcome.Failure(MusicError.SOURCE_FAILURE)
    } catch (_: Exception) {
        Outcome.Failure(MusicError.SOURCE_FAILURE)
    }
