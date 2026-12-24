package org.darknix.music.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.SearchResults
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.catalog_unavailable
import org.darknix.music.ui.resources.error_no_network
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class HoldersTest {
    private val source = FakeSource()

    private fun TestScope.search(text: String = "a") =
        SearchHolder(source, this).also {
            it.submit(text)
            advanceUntilIdle()
        }

    private fun SearchHolder.results() = (state as LoadState.Content).value

    private fun page(
        continuation: String?,
        vararg ids: String,
    ) = Outcome.Success(SearchResults(tracks = tracks(*ids), continuation = continuation))

    @Test
    fun noResultsIsNotAnError() =
        runTest {
            assertEquals(LoadState.Empty, search().state)
        }

    @Test
    fun aFailedCatalogSearchIsNotNoResults() =
        runTest {
            source.onSearch = { Outcome.Success(SearchResults(catalogError = MusicError.NO_NETWORK)) }
            val holder = search()
            assertEquals(MusicError.NO_NETWORK, holder.results().catalogError)
        }

    @Test
    fun aCatalogFailureIsShownAsUnavailableUnlessTheNetworkIsDown() {
        assertEquals(Res.string.catalog_unavailable, MusicError.SOURCE_FAILURE.catalogLabel())
        assertEquals(Res.string.error_no_network, MusicError.NO_NETWORK.catalogLabel())
    }

    @Test
    fun errorThenRetry() =
        runTest {
            source.onSearch = { Outcome.Failure(MusicError.NO_NETWORK) }
            val holder = search()
            assertEquals(LoadState.Error(MusicError.NO_NETWORK), holder.state)

            source.onSearch = { page(null, "1") }
            holder.retry()
            assertEquals(LoadState.Loading, holder.state)
            advanceUntilIdle()
            assertEquals(tracks("1"), holder.results().tracks)
        }

    @Test
    fun anExceptionBecomesAnErrorWithoutItsMessage() =
        runTest {
            source.onSearch = { error("https://secret") }
            assertEquals(LoadState.Error(MusicError.SOURCE_FAILURE), search().state)
        }

    @Test
    fun blankQueryIsIgnored() =
        runTest {
            var calls = 0
            source.onSearch = {
                calls++
                page(null)
            }
            search("   ")
            assertEquals(0, calls)
        }

    @Test
    fun aNewQueryCancelsThePreviousOne() =
        runTest {
            val slow = CompletableDeferred<Unit>()
            source.onSearch = {
                if (it == "a") slow.await()
                page(null, it)
            }
            val holder = search("a")
            holder.submit("b")
            advanceUntilIdle()
            slow.complete(Unit)
            advanceUntilIdle()
            assertEquals(tracks("b"), holder.results().tracks)
        }

    @Test
    fun loadMoreAppendsOnlyNewTracks() =
        runTest {
            source.onSearch = { page("t1", "1", "2") }
            source.onMore = { page("t2", "2", "3") }
            val holder = search()
            var focus: String? = null
            holder.loadMore { focus = it }
            holder.loadMore()
            advanceUntilIdle()
            assertEquals(tracks("1", "2", "3"), holder.results().tracks)
            assertEquals("t2", holder.results().continuation)
            assertEquals("3", focus)
        }

    @Test
    fun aRepeatedContinuationEndsTheList() =
        runTest {
            source.onSearch = { page("t1", "1") }
            source.onMore = { page("t1", "2") }
            val holder = search()
            holder.loadMore()
            advanceUntilIdle()
            assertNull(holder.results().continuation)
        }

    @Test
    fun aFailedNextPageKeepsTheTracks() =
        runTest {
            source.onSearch = { page("t1", "1") }
            source.onMore = { Outcome.Failure(MusicError.NO_NETWORK) }
            val holder = search()
            holder.loadMore()
            advanceUntilIdle()
            assertEquals(MusicError.NO_NETWORK, holder.moreError)
            assertEquals(false, holder.loadingMore)
            assertEquals("t1", holder.results().continuation)
        }

    @Test
    fun aPageLoadsAtOnceAndCanBeEmpty() =
        runTest {
            val holder = PageHolder<List<String>>(this, { it.isEmpty() }) { Outcome.Success(emptyList()) }
            assertEquals(LoadState.Loading, holder.state)
            advanceUntilIdle()
            assertEquals(LoadState.Empty, holder.state)
        }
}
