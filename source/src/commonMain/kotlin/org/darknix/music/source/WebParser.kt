package org.darknix.music.source

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.Track
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Réponses du YouTube classique. Les « renderers » sont cherchés par leur nom, où qu'ils soient, et une
 * entrée incomplète est ignorée : la forme des réponses change souvent.
 *
 * Une vidéo sans durée (direct, première à venir) est écartée : elle ne se lit pas en flux direct.
 */
internal object WebParser {
    class Page(
        val tracks: List<Track>,
        val continuation: String?,
    )

    fun search(root: JsonObject): Page {
        // La colonne secondaire n'est pas lue : ce sont des mises en avant, pas des résultats.
        val results =
            listOfNotNull(
                root.path("contents", "twoColumnSearchResultsRenderer", "primaryContents") ?: root["contents"],
                root["onResponseReceivedCommands"],
            )
        val token =
            results
                .flatMap { it.all("continuationItemRenderer") }
                .firstNotNullOfOrNull { it.path("continuationEndpoint", "continuationCommand", "token").string() }
        return Page(results.flatMap(::videos).distinctBy { it.id }, token)
    }

    /** La file « RD… » affichée à côté de la vidéo. */
    fun mix(root: JsonObject): List<Track> = root.all("playlist").flatMap(::videos).distinctBy { it.id }

    /** Les vidéos liées, dans la colonne à côté de la vidéo. */
    fun related(root: JsonObject): List<Track> = root.all("secondaryResults").flatMap(::videos).distinctBy { it.id }

    private val VIDEO_KEYS =
        setOf("videoRenderer", "compactVideoRenderer", "playlistPanelVideoRenderer", "lockupViewModel")

    private fun videos(element: JsonElement): List<Track> =
        buildList {
            fun walk(node: JsonElement) {
                when (node) {
                    is JsonObject ->
                        node.forEach { (key, value) ->
                            when {
                                // Le double d'une entrée de file (clip et audio) n'est pas un titre de plus.
                                key == "counterpart" -> Unit
                                key in VIDEO_KEYS && value is JsonObject ->
                                    (if (key == "lockupViewModel") lockup(value) else renderer(value))?.let(::add)
                                else -> walk(value)
                            }
                        }
                    is JsonArray -> node.forEach(::walk)
                    else -> Unit
                }
            }
            walk(element)
        }

    private fun renderer(video: JsonObject): Track? {
        val id = video["videoId"].string() ?: return null
        val title = video["title"].text() ?: return null
        val duration = video["lengthText"].text()?.let(::parseClock) ?: return null
        val channel =
            listOf("ownerText", "longBylineText", "shortBylineText").firstNotNullOfOrNull { video[it].text() }
        return track(id, title, channel, duration, video.path("thumbnail", "thumbnails"))
    }

    private fun lockup(video: JsonObject): Track? {
        if (video["contentType"].string() != "LOCKUP_CONTENT_TYPE_VIDEO") return null
        val id = video["contentId"].string() ?: return null
        val metadata = video.path("metadata", "lockupMetadataViewModel")
        val title = metadata.path("title", "content").string() ?: return null
        val image = video.path("contentImage", "thumbnailViewModel")
        val duration =
            image
                ?.all("thumbnailBadgeViewModel")
                ?.firstNotNullOfOrNull { badge -> badge.path("text").string()?.let(::parseClock) }
                ?: return null
        val channel =
            metadata
                ?.all("metadataParts")
                ?.firstOrNull()
                ?.let { (it as? JsonArray)?.firstOrNull() }
                .path("text", "content")
                .string()
        return track(id, title, channel, duration, image.path("image", "sources"))
    }

    private fun track(
        id: String,
        title: String,
        channel: String?,
        duration: Duration,
        thumbnails: JsonElement?,
    ) = Track(
        id = id,
        title = title,
        // Sans identifiant : une chaîne n'est pas une page d'artiste.
        artists = listOfNotNull(channel?.let { Artist(null, it) }),
        duration = duration,
        artworkUrl =
            (thumbnails as? JsonArray)
                ?.lastOrNull()
                .path("url")
                .string()
                ?.let(::absoluteUrl),
    )

    private val CLOCK = Regex("\\d{1,3}(?::\\d{2}){1,2}")

    private fun parseClock(text: String): Duration? {
        val trimmed = text.trim()
        if (!CLOCK.matches(trimmed)) return null
        return trimmed.split(':').fold(0L) { total, part -> total * 60 + part.toLong() }.seconds
    }

    private fun JsonElement?.path(vararg keys: String): JsonElement? =
        keys.fold(this) { node, key -> (node as? JsonObject)?.get(key) }

    private fun JsonElement?.string(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(String::isNotBlank)

    private fun JsonElement?.text(): String? =
        path("simpleText").string()
            ?: (path("runs") as? JsonArray)
                ?.joinToString("") { (it.path("text") as? JsonPrimitive)?.content.orEmpty() }
                ?.takeIf(String::isNotBlank)

    /** Toutes les valeurs rangées sous [key], dans l'ordre de la réponse. */
    private fun JsonElement.all(key: String): List<JsonElement> =
        buildList {
            fun walk(node: JsonElement) {
                when (node) {
                    is JsonObject ->
                        node.forEach { (name, value) ->
                            if (name == key) add(value) else walk(value)
                        }
                    is JsonArray -> node.forEach(::walk)
                    else -> Unit
                }
            }
            walk(this@all)
        }
}

internal fun absoluteUrl(url: String): String = if (url.startsWith("//")) "https:$url" else url
