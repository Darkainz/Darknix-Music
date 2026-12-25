package org.darknix.music.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.darknix.music.domaine.Outcome
import org.darknix.music.source.MusicSource
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Les dernières pochettes décodées. Utilisé seulement depuis le fil principal. */
internal class ArtworkCache(
    private val source: MusicSource,
    private val capacity: Int = 80,
) {
    private val images = LinkedHashMap<String, ImageBitmap>()

    fun peek(url: String): ImageBitmap? = images[url]

    /** Null si la pochette ne peut pas être lue ; un échec n'est pas retenu. */
    suspend fun load(url: String): ImageBitmap? {
        images.remove(url)?.let {
            images[url] = it
            return it
        }
        val bytes = (safely { source.artwork(url) } as? Outcome.Success)?.value ?: return null
        val image =
            withContext(Dispatchers.Default) {
                try {
                    bytes.decodeToImageBitmap()
                } catch (_: Exception) {
                    null
                }
            } ?: return null
        images[url] = image
        while (images.size > capacity) images.remove(images.keys.first())
        return image
    }
}

internal val LocalArtworks = compositionLocalOf<ArtworkCache?> { null }

/** Pochette, ou un fond uni tant qu'elle manque. Décorative : le titre est toujours écrit à côté. */
@Composable
internal fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
) {
    val cache = LocalArtworks.current
    val image by produceState(url?.let { cache?.peek(it) }, url, cache) {
        value = url?.let { cache?.load(it) }
    }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Palette.surfaceHigh)) {
        image?.let { Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
