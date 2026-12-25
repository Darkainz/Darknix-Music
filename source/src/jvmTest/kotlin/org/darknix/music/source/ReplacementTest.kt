package org.darknix.music.source

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.StreamInfo
import org.darknix.music.domaine.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private fun song(
    id: String,
    title: String,
    channel: String,
    seconds: Int? = 200,
) = Track(id, title, listOfNotNull(channel.ifEmpty { null }?.let { Artist(null, it) }), duration = seconds?.seconds)

private val wanted = song("topic", "Déjà Vu (feat. Guest)", "The Band")
private val refused = Outcome.Failure(MusicError.STREAM_REFUSED)
private val stream = Outcome.Success(StreamInfo("url", "audio/test"))

private fun ids(vararg found: Track) = replacements(wanted, found.toList()).map { it.id }

class ReplacementTest {
    @Test
    fun acceptsTheSameSongUnderItsUsualDressings() {
        assertEquals(listOf("a"), ids(song("a", "The Band - Deja Vu (Official Music Video)", "Label")))
        assertEquals(listOf("a"), ids(song("a", "Déjà Vu [Official Audio]", "TheBandVEVO", 204)))
        assertEquals(listOf("a"), ids(song("a", "The Band - Déjà Vu | Lyrics", "Some lyrics", 199)))
        assertEquals(listOf("a"), ids(song("a", "The Band - Deja Vu ft. Guest (Visualizer)", "Label")))
        assertEquals(listOf("a"), ids(song("a", "Deja Vu - The Band", "Label")))
    }

    @Test
    fun rejectsAnythingThatMayBeAnotherRecording() {
        val others =
            listOf(
                "The Band - Deja Vu (Live)",
                "The Band - Deja Vu (Someone Remix)",
                "Deja Vu - The Band cover by Someone",
                "The Band - Deja Vu karaoke",
                "The Band - Deja Vu (sped up)",
                "The Band - Deja Vu Part 2",
                "The Band - Another Song",
                "Other Band - Deja Vu",
                "Deja Vu",
            )
        others.forEach { assertEquals(emptyList(), ids(song("a", it, "Label")), it) }
    }

    @Test
    fun aVersionMarkerAfterTheGuestIsNotSwallowedWithTheGuest() {
        val others =
            listOf(
                "The Band - Deja Vu ft. Guest (Instrumental)",
                "The Band - Deja Vu feat. Guest [Karaoke]",
                "The Band - Deja Vu ft. Guest (Live)",
                "The Band - Deja Vu ft. Guest Remix",
                "The Band - Deja Vu ft. Guest Instrumental",
                "The Band - Deja Vu (feat. Guest Remix)",
            )
        others.forEach { assertEquals(emptyList(), ids(song("a", it, "Label")), it) }
    }

    @Test
    fun aWantedRemixWithoutBracketsDoesNotAcceptTheOriginal() {
        val remix = wanted.copy(title = "Deja Vu ft. Guest Remix")

        assertEquals(emptyList(), replacements(remix, listOf(song("a", "Deja Vu", "The Band"))))
        assertEquals(
            listOf("b"),
            replacements(remix, listOf(song("b", "The Band - Deja Vu ft. Guest Remix", "Label"))).map { it.id },
        )
    }

    @Test
    fun rejectsTheRefusedVideoTopicUploadsAndDistantDurations() {
        assertEquals(emptyList(), ids(song("topic", "Deja Vu", "The Band")))
        assertEquals(emptyList(), ids(song("a", "Deja Vu", "The Band - Topic")))
        assertEquals(emptyList(), ids(song("a", "Deja Vu", "The Band", 240)))
    }

    @Test
    fun anUnannouncedGuestNeedsAnAlmostIdenticalDuration() {
        val remixLike = song("a", "The Band - Deja Vu ft. Stranger", "The Band", 203)
        val exact = song("b", "The Band - Deja Vu ft. Stranger", "The Band", 202)
        val plain = song("c", "Deja Vu", "The Band", 206)

        assertEquals(listOf("c", "b"), ids(remixLike, exact, plain))
    }

    @Test
    fun withoutADurationOnlyTheArtistChannelIsTrusted() {
        val unknown = wanted.copy(duration = null)
        val found = listOf(song("label", "The Band - Deja Vu", "Label"), song("own", "Deja Vu", "The Band"))

        assertEquals(listOf("own"), replacements(unknown, found).map { it.id })
    }

    @Test
    fun theArtistChannelComesFirstThenTheClosestDuration() =
        assertEquals(
            listOf("own", "close", "far"),
            ids(
                song("far", "The Band - Deja Vu", "Label", 206),
                song("close", "The Band - Deja Vu", "Label", 201),
                song("own", "Deja Vu", "The Band", 205),
            ),
        )

    @Test
    fun aRefusedTrackPlaysTheFirstCandidateThatAnswers() =
        runTest {
            val asked = mutableListOf<String>()
            val result =
                streamWithFallback(
                    wanted,
                    extract = {
                        asked += it
                        if (it == "c2") stream else refused
                    },
                    search = { query ->
                        assertEquals("The Band ${wanted.title}", query)
                        Outcome.Success(listOf("c1", "c2", "c3").map { song(it, "Deja Vu", "The Band") })
                    },
                )

            assertEquals(stream, result)
            assertEquals(listOf("topic", "topic", "c1", "c2"), asked)
        }

    @Test
    fun anOrdinaryVideoRefusedOnceIsAskedAgainBeforeAnyReplacement() =
        runTest {
            val asked = mutableListOf<String>()
            val result =
                streamWithFallback(
                    wanted,
                    extract = {
                        asked += it
                        if (asked.size == 1) refused else stream
                    },
                    search = { error("no search") },
                )

            assertEquals(stream, result)
            assertEquals(listOf("topic", "topic"), asked)
        }

    @Test
    fun aTopicUploadIsNotAskedTwice() =
        runTest {
            val asked = mutableListOf<String>()
            val result =
                streamWithFallback(
                    song("t", "Deja Vu", "The Band - Topic"),
                    extract = {
                        asked += it
                        refused
                    },
                    search = { Outcome.Success(emptyList()) },
                )

            assertEquals(refused, result)
            assertEquals(listOf("t"), asked)
        }

    @Test
    fun onlyAFewCandidatesAreTriedThenTheRefusalRemains() =
        runTest {
            val asked = mutableListOf<String>()
            val result =
                streamWithFallback(
                    wanted,
                    extract = {
                        asked += it
                        refused
                    },
                    search = { Outcome.Success((1..9).map { song("c$it", "Deja Vu", "The Band") }) },
                )

            assertEquals(refused, result)
            assertEquals(5, asked.size)
        }

    @Test
    fun aNetworkFailureIsNotReplacedAndStaysRetryable() =
        runTest {
            val offline = Outcome.Failure(MusicError.NO_NETWORK)

            assertEquals(offline, streamWithFallback(wanted, { offline }, { error("no search") }))
            assertEquals(offline, streamWithFallback(wanted, { refused }, { offline }))
            assertEquals(
                refused,
                streamWithFallback(wanted, { refused }, { Outcome.Failure(MusicError.SOURCE_FAILURE) }),
            )
        }

    @Test
    fun cancellingStopsTheFallback() =
        runTest {
            val searching = CompletableDeferred<Unit>()
            val asked = mutableListOf<String>()
            val job =
                launch {
                    streamWithFallback(
                        wanted,
                        extract = {
                            asked += it
                            refused
                        },
                        search = {
                            searching.complete(Unit)
                            awaitCancellation()
                        },
                    )
                }
            searching.await()
            job.cancel()
            job.join()

            assertTrue(job.isCancelled)
            assertEquals(listOf("topic", "topic"), asked)
        }
}
