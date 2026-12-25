package org.darknix.music.lecteur

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec

/**
 * Donne à ExoPlayer les octets d'un [ChunkedReader]. L'adresse vue par Media3 est fictive :
 * la vraie URL ne peut donc pas sortir dans ses journaux.
 */
@UnstableApi
internal class ChunkedDataSource(
    private val newReader: () -> ChunkedReader,
) : BaseDataSource(true) {
    private var reader: ChunkedReader? = null
    private var uri: Uri? = null

    /** Octets encore à lire, ou [C.LENGTH_UNSET]. */
    private var remaining = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val opened = newReader()
        if (!opened.seek(dataSpec.position)) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        reader = opened
        uri = dataSpec.uri
        remaining =
            if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else {
                opened.length?.minus(dataSpec.position) ?: C.LENGTH_UNSET.toLong()
            }
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val limit = if (remaining > 0) minOf(remaining, length.toLong()).toInt() else length
        val count = checkNotNull(reader).read(buffer, offset, limit)
        if (count < 0) return C.RESULT_END_OF_INPUT
        if (remaining > 0) remaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        val opened = reader ?: return
        reader = null
        uri = null
        opened.close()
        transferEnded()
    }
}
