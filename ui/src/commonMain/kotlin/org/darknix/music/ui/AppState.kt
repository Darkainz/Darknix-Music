package org.darknix.music.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.darknix.music.bibliotheque.Library
import org.darknix.music.bibliotheque.LibraryState
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.AlbumPage
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.ArtistPage
import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.Playlist
import org.darknix.music.domaine.PlaylistPage
import org.darknix.music.domaine.Track
import org.darknix.music.paroles.LyricsProvider
import org.darknix.music.source.MusicSource
import org.darknix.music.source.ReleaseSource

internal enum class ResultsTab { TRACKS, ALBUMS, ARTISTS, PLAYLISTS }

/** Les rubriques du menu latéral de la télé ; la recherche est l'accueil. */
internal enum class Section { SEARCH, FAVORITES, RECENTS, PLAYLISTS, SETTINGS }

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

    class Favorites(
        val tracks: StateFlow<LibraryList<Track>>,
    ) : Screen

    class Recents(
        val tracks: StateFlow<LibraryList<Track>>,
    ) : Screen

    /** La liste des playlists. Avec [adding], elle sert à choisir où ajouter ce titre. */
    class Playlists(
        val playlists: StateFlow<LibraryList<Playlist>>,
        val adding: Track?,
    ) : Screen {
        val name = TextFieldState()
    }

    class LocalPlaylist(
        val playlist: Playlist,
        val tracks: StateFlow<LibraryList<Track>>,
    ) : Screen

    class ConfirmDeletion(
        val playlist: Playlist,
    ) : Screen

    data object ConfirmHistoryClearing : Screen

    data object Settings : Screen

    data object Licences : Screen

    class LicenceText(
        val component: Component,
    ) : Screen
}

/** Sans fournisseur, rien n'est demandé à personne. */
private object NoLyrics : LyricsProvider {
    override suspend fun find(track: Track): Outcome<Lyrics?> = Outcome.Success(null)
}

private object NoReleases : ReleaseSource {
    override suspend fun latestTag(): Outcome<String?> = Outcome.Success(null)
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
    internal val library: StateFlow<LibraryState> = MutableStateFlow(LibraryState.Unavailable(newer = false)),
    lyricsProvider: LyricsProvider = NoLyrics,
    phoneKeyboard: PhoneKeyboard? = null,
    internal val preferences: Preferences = Preferences(MemorySettingsStore()),
    releases: ReleaseSource = NoReleases,
) {
    private var nextId = 0
    private val stack = mutableStateListOf(entry(Screen.Home, childScope()))
    internal val artworks = ArtworkCache(source)
    internal val lyrics = LyricsHolder(lyricsProvider, childScope())
    internal val phone = PhoneEntry(phoneKeyboard, childScope(), ::searchFromPhone)
    internal val updates = UpdateCheck(releases, preferences, childScope())

    init {
        updates.run()
    }

    /** Les paroles à la place de la file, sur « En cours ». */
    internal var showLyrics by mutableStateOf(false)
    internal val query = TextFieldState()
    internal var queryText: String
        get() = query.text.toString()
        set(value) = query.setTextAndPlaceCursorAtEnd(value)

    /** La dernière écriture dans la bibliothèque a échoué. */
    internal var writeFailed by mutableStateOf(false)
        private set

    internal val current: NavEntry get() = stack.last()

    val canGoBack: Boolean get() = stack.size > 1

    /** La rubrique du menu dont relève l'écran courant. */
    internal val section: Section
        get() =
            stack.asReversed().firstNotNullOfOrNull {
                when (it.screen) {
                    is Screen.Favorites -> Section.FAVORITES
                    is Screen.Recents -> Section.RECENTS
                    is Screen.Playlists, is Screen.LocalPlaylist -> Section.PLAYLISTS
                    Screen.Settings, Screen.Licences, is Screen.LicenceText -> Section.SETTINGS
                    else -> null
                }
            } ?: Section.SEARCH

    /**
     * Choix dans le menu : la rubrique remplace les écrans empilés, pour que « Retour » ramène à
     * l'accueil. Déjà ouverte, son écran est gardé.
     */
    internal fun openSection(section: Section) {
        if (stack.getOrNull(1)?.screen?.isRootOf(section) == true) {
            while (stack.size > 2) back()
            return
        }
        if (section == Section.SEARCH && !canGoBack) {
            current.focus.reset()
            return
        }
        while (back()) {}
        when (section) {
            Section.SEARCH -> {}
            Section.FAVORITES -> openFavorites()
            Section.RECENTS -> openRecents()
            Section.PLAYLISTS -> openPlaylists()
            Section.SETTINGS -> openSettings()
        }
    }

    private fun Screen.isRootOf(section: Section) =
        when (section) {
            Section.SEARCH -> false
            Section.FAVORITES -> this is Screen.Favorites
            Section.RECENTS -> this is Screen.Recents
            // Avec un titre à ajouter, l'écran sert à choisir : ce n'est pas la rubrique.
            Section.PLAYLISTS -> this is Screen.Playlists && adding == null
            Section.SETTINGS -> this == Screen.Settings
        }

    /** Faux sur l'accueil : le retour appartient alors au système. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex).scope.cancel()
        writeFailed = false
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

    /** Premier ou arrière-plan : la page de saisie par téléphone ne reste pas ouverte hors de vue. */
    fun setForeground(foreground: Boolean) {
        phone.setForeground(foreground)
        // Une télé peut garder l'application ouverte des jours : le retour est l'occasion de redemander.
        if (foreground) updates.run()
    }

    private fun searchFromPhone(text: String) {
        // Un autre écran a pu s'ouvrir avant que celui de la recherche ne soit retiré.
        if (current.screen != Screen.Home) return
        queryText = text
        search()
        if (current.screen != Screen.Home) phone.hide()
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

    internal fun openFavorites() = openList { Screen.Favorites(libraryList(it) { library -> library.favorites }) }

    internal fun openRecents() = openList { Screen.Recents(libraryList(it) { library -> library.history }) }

    internal fun openPlaylists(adding: Track? = null) =
        openList { scope -> Screen.Playlists(libraryList(scope) { it.playlists }, adding) }

    internal fun open(
        playlist: Playlist,
        local: Boolean,
    ) {
        if (!local) return open(playlist)
        openList { scope ->
            Screen.LocalPlaylist(playlist, libraryList(scope) { it.playlistTracks(playlist.id) })
        }
    }

    internal fun openSettings() = openList { Screen.Settings }

    internal fun openLicences() = openList { Screen.Licences }

    internal fun openLicence(component: Component) = openList { Screen.LicenceText(component) }

    internal fun askToDelete(playlist: Playlist) = openList { Screen.ConfirmDeletion(playlist) }

    internal fun askToClearHistory() = openList { Screen.ConfirmHistoryClearing }

    /** Les identifiants des favoris ; null tant que la bibliothèque ne peut pas servir. */
    internal fun favoriteIds(): Flow<Set<String>?> =
        library.lists { it.favorites }.map { list ->
            (list as? LibraryList.Items)?.values?.mapTo(mutableSetOf()) { it.id }
        }

    internal fun setFavorite(
        track: Track,
        favorite: Boolean,
    ) = write { setFavorite(track, favorite) }

    /** Depuis le choix d'une playlist : ajoute le titre retenu à l'ouverture, puis revient. */
    internal fun addTo(playlist: Playlist) {
        val track = (current.screen as? Screen.Playlists)?.adding ?: return
        write { addToPlaylist(playlist.id, track) }
        back()
    }

    /** Crée la playlist nommée dans le champ, et y met le titre à ajouter s'il y en a un. */
    internal fun createPlaylist() {
        val screen = current.screen as? Screen.Playlists ?: return
        val title =
            screen.name.text
                .toString()
                .trim()
        if (title.isEmpty()) return
        screen.name.setTextAndPlaceCursorAtEnd("")
        val track = screen.adding
        write {
            val playlist = createPlaylist(title)
            if (track != null) addToPlaylist(playlist.id, track)
        }
        if (track != null) back()
    }

    internal fun removeFromPlaylist(
        playlistId: String,
        trackId: String,
    ) = write { removeFromPlaylist(playlistId, trackId) }

    /** Après confirmation : supprime la playlist et quitte aussi son écran, qui n'a plus d'objet. */
    internal fun confirmDeletion() {
        val playlist = (current.screen as? Screen.ConfirmDeletion)?.playlist ?: return
        write { deletePlaylist(playlist.id) }
        back()
        if ((current.screen as? Screen.LocalPlaylist)?.playlist?.id == playlist.id) back()
    }

    internal fun confirmHistoryClearing() {
        if (current.screen != Screen.ConfirmHistoryClearing) return
        write { clearHistory() }
        back()
        // Le bouton d'effacement disparaît avec la liste.
        current.focus.reset()
    }

    /** Écrit dans la portée de l'application : l'écran d'où part la demande peut se fermer aussitôt. */
    private fun write(action: suspend Library.() -> Unit) {
        val ready = library.value as? LibraryState.Ready ?: return
        writeFailed = false
        parentScope.launch {
            try {
                ready.library.action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                writeFailed = true
            }
        }
    }

    private fun <T> libraryList(
        scope: CoroutineScope,
        query: (Library) -> Flow<List<T>>,
    ): StateFlow<LibraryList<T>> = library.lists(query).stateIn(scope, SharingStarted.Eagerly, LibraryList.Loading)

    private fun openList(screen: (CoroutineScope) -> Screen) {
        val scope = childScope()
        push(screen(scope), scope)
    }

    private fun push(
        screen: Screen,
        scope: CoroutineScope,
    ) {
        writeFailed = false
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
