package org.darknix.music.lecteur

import org.darknix.music.domaine.MusicError
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executors

/** Échec de lecture du flux. Sans cause ni URL : le message peut finir dans un journal. */
class StreamReadException(
    val error: MusicError,
    /** Statut HTTP de la réponse refusée, ou null. */
    val httpStatus: Int? = null,
) : IOException("stream read failed: $error")

/** Réponse à une requête « Range ». [cancel] coupe la connexion, depuis n'importe quel fil. */
class RangeResponse(
    val body: InputStream,
    /** Taille totale du flux, si le serveur la donne. */
    val totalLength: Long?,
    val cancel: () -> Unit,
)

fun interface RangeFetcher {
    /** Abandon définitif : un [fetch] en cours échoue sans attendre le serveur. Depuis n'importe quel fil. */
    fun cancel() {}

    /** Demande les octets [start]..[endInclusive]. Null si [start] est au-delà de la fin du flux. */
    @Throws(StreamReadException::class)
    fun fetch(
        start: Long,
        endInclusive: Long,
    ): RangeResponse?
}

/**
 * Lit un flux par requêtes bornées de [chunkSize] octets, au fur et à mesure de la demande.
 * Un seul fil lit et déplace ; [close] peut venir d'un autre fil, et ne le bloque pas.
 */
class ChunkedReader(
    private val fetcher: RangeFetcher,
    private val chunkSize: Long,
    contentLength: Long? = null,
) {
    /** Taille totale, connue d'avance ou apprise de la première réponse. */
    var length: Long? = contentLength
        private set

    var position = 0L
        private set

    /** Dernier échec : certains lecteurs le prennent pour une simple fin de flux. */
    @Volatile
    var failure: MusicError? = null
        private set

    @Volatile
    private var response: RangeResponse? = null

    /** Statut HTTP du dernier échec, ou null. */
    @Volatile
    var failureStatus: Int? = null
        private set

    @Volatile
    private var closed = false

    /** Octets encore attendus de la plage en cours. */
    private var remaining = 0L
    private var received = 0L

    /** Comme [InputStream.read] : -1 à la fin du flux. */
    @Throws(StreamReadException::class)
    fun read(
        buffer: ByteArray,
        offset: Int,
        size: Int,
    ): Int {
        if (size == 0) return 0
        while (true) {
            if (closed) fail(MusicError.SOURCE_FAILURE)
            if (length?.let { position >= it } == true) return -1
            val current = response ?: open() ?: return -1
            val count =
                try {
                    current.body.read(buffer, offset, minOf(size.toLong(), remaining).toInt())
                } catch (_: Exception) {
                    -1
                }
            if (count > 0) {
                position += count
                received += count
                remaining -= count
                if (remaining == 0L) release()
                return count
            }
            // Connexion coupée : on reprend où l'on en est, sauf si la plage n'a rien donné.
            val progressed = received > 0
            release()
            if (!progressed) fail(MusicError.NO_NETWORK)
        }
    }

    /** Faux si [target] est hors du flux. */
    fun seek(target: Long): Boolean {
        if (target < 0 || length?.let { target > it } == true) return false
        if (target != position) {
            release()
            position = target
        }
        failure = null
        failureStatus = null
        return true
    }

    /** Coupe la connexion en cours. La lecture suivante en ouvre une autre. */
    fun release() {
        response?.let { it.closeQuietly() }
        response = null
    }

    /**
     * Abandon définitif : la lecture en cours échoue. La coupure se fait à part, car couper une
     * connexion peut attendre la fin d'une lecture figée.
     */
    fun close() {
        closed = true
        canceller.execute {
            fetcher.cancel()
            response?.closeQuietly()
        }
    }

    private fun open(): RangeResponse? {
        var end = position + chunkSize - 1
        length?.let { end = minOf(end, it - 1) }
        val opened =
            try {
                fetcher.fetch(position, end)
            } catch (e: StreamReadException) {
                failureStatus = e.httpStatus
                fail(e.error, e.httpStatus)
            }
        if (opened == null) {
            // Fin annoncée plus loin que la position : le flux est plus court que prévu.
            if (length != null) fail(MusicError.SOURCE_FAILURE)
            return null
        }
        length = length ?: opened.totalLength
        remaining = end - position + 1
        received = 0
        response = opened
        if (closed) opened.closeQuietly()
        return opened
    }

    private fun RangeResponse.closeQuietly() {
        try {
            cancel()
        } catch (_: Exception) {
            // La connexion est déjà perdue.
        }
    }

    private fun fail(
        error: MusicError,
        httpStatus: Int? = null,
    ): Nothing {
        failure = error
        throw StreamReadException(error, httpStatus)
    }

    private companion object {
        /** Plusieurs fils : une coupure figée ne retarde pas les suivantes. */
        private val canceller =
            Executors.newCachedThreadPool { Thread(it, "stream-cancel").apply { isDaemon = true } }
    }
}
