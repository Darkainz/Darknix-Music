package org.darknix.music.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.source.MusicSource

internal enum class ResultsTab { TRACKS, ALBUMS, ARTISTS, PLAYLISTS }

internal sealed interface Screen {
    data object Home : Screen

    class Results(
        val search: SearchHolder,
    ) : Screen {
        var tab by mutableStateOf(ResultsTab.TRACKS)
        var lists by mutableStateOf(newLists())
            private set

        fun scrollToTop() {
            lists = newLists()
            tab = ResultsTab.TRACKS
        }

        private fun newLists() = ResultsTab.entries.associateWith { LazyListState() }
    }

    class PlaylistDetail(
        val playlist: Playlist,
        val page: PageHolder<PlaylistPage>,
    ) : Screen

    class AlbumDetail(
        val album: Album,
        val page: PageHolder<AlbumPage>,
    ) : Screen

    class ArtistDetail(
        val artist: Artist,
        val page: PageHolder<ArtistPage>,
    ) : Screen

    data object NowPlaying : Screen
}

/** Un écran empilé, avec ce qu'il faut retrouver au retour. */
internal class NavEntry(
    val screen: Screen,
    val id: Int,
    val scope: CoroutineScope,
) {
    val focus = FocusMemory()
    val list = LazyListState()
}

/**
 * Ce qui survit aux recompositions : la pile des écrans et la saisie. L'application la crée une fois ;
 * [parentScope] doit être confiné au fil principal.
 */
class AppState(
    internal val source: MusicSource,
    private val parentScope: CoroutineScope,
) {
    private var nextId = 0
    private val stack = mutableStateListOf(entry(Screen.Home, childScope()))
    internal val artworks = ArtworkCache(source)
    internal val query = TextFieldState()
    internal var queryText: String
        get() = query.text.toString()
        set(value) = query.setTextAndPlaceCursorAtEnd(value)

    internal val current: NavEntry get() = stack.last()

    val canGoBack: Boolean get() = stack.size > 1

    /** Faux sur l'accueil : le retour appartient alors au système. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex).scope.cancel()
        current.focus.arm()
        return true
    }

    internal fun search() {
        if (queryText.isBlank()) return
        val results = current.screen as? Screen.Results
        if (results != null) {
            current.focus.reset()
            results.scrollToTop()
            results.search.submit(queryText)
        } else {
            val scope = childScope()
            val holder = SearchHolder(source, scope)
            holder.submit(queryText)
            push(Screen.Results(holder), scope)
        }
    }

    internal fun open(playlist: Playlist) {
        val scope = childScope()
        val page = PageHolder(scope, { it.tracks.isEmpty() }) { source.playlist(playlist.id) }
        push(Screen.PlaylistDetail(playlist, page), scope)
    }

    internal fun open(album: Album) {
        val id = album.id ?: return
        val scope = childScope()
        val page = PageHolder(scope, { it.tracks.isEmpty() }) { source.album(id) }
        push(Screen.AlbumDetail(album, page), scope)
    }

    internal fun open(artist: Artist) {
        val id = artist.id ?: return
        val scope = childScope()
        val page = PageHolder<ArtistPage>(scope, { it.playlists.isEmpty() }) { source.artist(id) }
        push(Screen.ArtistDetail(artist, page), scope)
    }

    internal fun openNowPlaying() {
        if (current.screen != Screen.NowPlaying) push(Screen.NowPlaying, childScope())
    }

    private fun push(
        screen: Screen,
        scope: CoroutineScope,
    ) {
        stack.add(entry(screen, scope))
    }

    private fun entry(
        screen: Screen,
        scope: CoroutineScope,
    ) = NavEntry(screen, nextId++, scope)

    private fun childScope(): CoroutineScope {
        val context = parentScope.coroutineContext
        return CoroutineScope(context + SupervisorJob(context[Job]))
    }
}
