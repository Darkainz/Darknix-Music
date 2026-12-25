package org.darknix.music.source

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Réponses enregistrées, puis réduites aux champs lus (le dépôt est public). */
class WebParserTest {
    private fun fixture(name: String): JsonObject =
        Json
            .parseToJsonElement(
                checkNotNull(javaClass.getResource("/youtube/$name.json")).readText(),
            ).jsonObject

    private fun List<Track>.ids() = map { it.id }

    @Test
    fun searchKeepsPlayableVideosOnceAndGivesTheNextPage() {
        val page = WebParser.search(fixture("web_search"))

        // Ni la vidéo sans durée, ni le doublon, ni la colonne secondaire.
        assertEquals(listOf("CCHdMIEGaaM", "5NV6Rdv1a3I"), page.tracks.ids())
        assertEquals("JETON-PAGE-2", page.continuation)
        val first = page.tracks.first()
        assertEquals("Daft Punk - Get Lucky (Official Video) feat. Pharrell Williams and Nile Rodgers", first.title)
        assertEquals(listOf(Artist(null, "convar HUN")), first.artists)
        assertEquals(4.minutes + 8.seconds, first.duration)
        assertEquals("https://i.ytimg.com/vi/CCHdMIEGaaM/hq720.jpg", first.artworkUrl)
    }

    @Test
    fun theLastSearchPageHasNoContinuation() {
        val page = WebParser.search(fixture("web_search_more"))

        assertEquals(listOf("L-h5Cs0Vpj0"), page.tracks.ids())
        assertNull(page.continuation)
    }

    @Test
    fun mixReadsTheQueueBesideTheVideo() {
        val tracks = WebParser.mix(fixture("web_mix"))

        assertEquals("5NV6Rdv1a3I", tracks.first().id)
        assertEquals(3, tracks.size)
        assertEquals(listOf(Artist(null, "Daft Punk")), tracks.first().artists)
    }

    @Test
    fun relatedKeepsVideosAndSkipsPlaylists() {
        val tracks = WebParser.related(fixture("web_watch"))

        assertEquals(listOf("xRFeoZprlj0", "IbERziyVeio", "XPFJOMBmn0E"), tracks.ids())
        assertEquals(1.hours + 16.minutes + 1.seconds, tracks.first().duration)
        assertEquals(listOf(Artist(null, "Dream Loop")), tracks.first().artists)
        assertEquals("https://i.ytimg.com/vi/xRFeoZprlj0/hqdefault.jpg", tracks.first().artworkUrl)
    }

    @Test
    fun unexpectedShapesGiveNothingInsteadOfFailing() {
        val odd =
            Json
                .parseToJsonElement(
                    """{"contents":{"videoRenderer":{"videoId":7,"title":[]},"lockupViewModel":{},"playlist":"x"}}""",
                ).jsonObject

        assertEquals(emptyList(), WebParser.search(odd).tracks)
        assertEquals(emptyList(), WebParser.mix(odd))
        assertEquals(emptyList(), WebParser.related(JsonObject(emptyMap())))
    }
}
