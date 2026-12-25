package org.darknix.music.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.darknix.music.bibliotheque.Library
import org.darknix.music.bibliotheque.LibraryState

internal enum class LibraryFailure { NEWER, NOT_OPENED, READ }

/** Une liste de la bibliothèque, telle qu'un écran la montre. */
internal sealed interface LibraryList<out T> {
    data object Loading : LibraryList<Nothing>

    data class Failed(
        val failure: LibraryFailure,
    ) : LibraryList<Nothing>

    data class Items<out T>(
        val values: List<T>,
    ) : LibraryList<T>
}

/** Suit [query] une fois la bibliothèque ouverte. Une lecture qui échoue ne fait pas tomber l'application. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> Flow<LibraryState>.lists(query: (Library) -> Flow<List<T>>): Flow<LibraryList<T>> =
    flatMapLatest { state ->
        when (state) {
            LibraryState.Opening -> flowOf(LibraryList.Loading)
            is LibraryState.Unavailable ->
                flowOf(
                    LibraryList.Failed(if (state.newer) LibraryFailure.NEWER else LibraryFailure.NOT_OPENED),
                )

            is LibraryState.Ready ->
                query(state.library)
                    .map<List<T>, LibraryList<T>> { LibraryList.Items(it) }
                    .catch {
                        if (it !is Exception) throw it
                        emit(LibraryList.Failed(LibraryFailure.READ))
                    }
        }
    }
