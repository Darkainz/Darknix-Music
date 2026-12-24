package org.darknix.music.source

import com.metrolist.innertubex.extraction.StreamResolveException
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.SearchResults
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class YouTubeMappingTest {
    private fun refused(
        reason: StreamResolveException.Reason,
        cause: Throwable? = null,
    ) = StreamResolveException(reason, "message", cause).toMusicError()

    @Test
    fun definitiveRefusalsAreNotTransient() {
        assertEquals(MusicError.STREAM_REFUSED, refused(StreamResolveException.Reason.UNAVAILABLE))
        assertEquals(MusicError.STREAM_REFUSED, refused(StreamResolveException.Reason.AGE_RESTRICTED))
    }

    @Test
    fun networkFailuresAreToldApartFromUnexpectedAnswers() {
        val network = StreamResolveException.Reason.NETWORK
        assertEquals(MusicError.NO_NETWORK, refused(network, IOException("coupure")))
        assertEquals(MusicError.NO_NETWORK, IOException("coupure").toMusicError())
        assertEquals(MusicError.SOURCE_FAILURE, refused(network, IllegalStateException()))
        assertEquals(MusicError.SOURCE_FAILURE, refused(StreamResolveException.Reason.NO_PLAYABLE_STREAM))
    }

    @Test
    fun albumsAreNotImplementedAndOnlyHttpsArtworkIsFetched() =
        runTest {
            YouTubeMusicSource().use {
                assertEquals(Outcome.Failure(MusicError.NOT_IMPLEMENTED), it.album("x"))
                assertEquals(Outcome.Failure(MusicError.SOURCE_FAILURE), it.artwork("file:///etc/passwd"))
                assertEquals(Outcome.Success(SearchResults()), it.search("  "))
            }
        }
}
