package org.darknix.music.lecteur

import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.StreamInfo
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Lecteur par plages bornées d'un flux, avec ses en-têtes. */
fun StreamInfo.openReader(
    diagnostics: Diagnostics = Diagnostics.NONE,
    trackId: String? = null,
): ChunkedReader {
    val fetcher = HttpRangeFetcher(url, headers)
    val observed = if (diagnostics.isEnabled) fetcher.logged(diagnostics, trackId) else fetcher
    return ChunkedReader(observed, chunkSizeBytes, contentLength)
}

/** Journalise la première plage, les plages lentes et les échecs : durée et statut, sans adresse. */
private fun RangeFetcher.logged(
    diagnostics: Diagnostics,
    trackId: String?,
): RangeFetcher {
    val fetcher = this
    return object : RangeFetcher {
        override fun cancel() = fetcher.cancel()

        override fun fetch(
            start: Long,
            endInclusive: Long,
        ): RangeResponse? {
            val mark = TimeSource.Monotonic.markNow()
            val response =
                try {
                    fetcher.fetch(start, endInclusive)
                } catch (e: StreamReadException) {
                    diagnostics.log(
                        DiagnosticStep.MEDIA,
                        trackId,
                        reason = e.error.name,
                        http = e.httpStatus,
                        elapsed = mark.elapsedNow(),
                    )
                    throw e
                }
            val elapsed = mark.elapsedNow()
            if (start == 0L || elapsed >= SLOW_RANGE) {
                val reason = if (start == 0L) "first_range" else "slow_range"
                diagnostics.log(DiagnosticStep.MEDIA, trackId, reason = reason, elapsed = elapsed)
            }
            return response
        }
    }
}

private val SLOW_RANGE = 2.seconds

/** Requêtes « Range » en HTTP. Aucune exception d'origine ne sort : leurs messages contiennent l'URL. */
internal class HttpRangeFetcher(
    private val url: String,
    private val headers: Map<String, String>,
) : RangeFetcher {
    @Volatile
    private var cancelled = false

    @Volatile
    private var pending: Future<*>? = null

    @Volatile
    private var connecting: HttpURLConnection? = null

    /**
     * La requête part sur un autre fil : [HttpURLConnection.disconnect] n'interrompt pas une connexion
     * pas encore établie, alors que l'attente du résultat, elle, s'annule toujours.
     */
    override fun fetch(
        start: Long,
        endInclusive: Long,
    ): RangeResponse? {
        val task =
            object : FutureTask<RangeResponse?>(Callable { request(start, endInclusive) }) {
                // Réponse arrivée après l'abandon : personne ne la lira.
                override fun set(value: RangeResponse?) {
                    super.set(value)
                    if (isCancelled) value?.cancel?.invoke()
                }
            }
        pending = task
        if (cancelled) task.cancel(false)
        requests.execute(task)
        return try {
            task.get()
        } catch (e: ExecutionException) {
            throw e.cause as? StreamReadException ?: StreamReadException(MusicError.SOURCE_FAILURE)
        } catch (_: CancellationException) {
            throw StreamReadException(MusicError.SOURCE_FAILURE)
        } catch (_: InterruptedException) {
            // Media3 interrompt son fil de chargement pour l'arrêter.
            task.cancel(false)
            connecting?.disconnect()
            Thread.currentThread().interrupt()
            throw StreamReadException(MusicError.SOURCE_FAILURE)
        }
    }

    override fun cancel() {
        cancelled = true
        pending?.cancel(false)
        connecting?.disconnect()
    }

    private fun request(
        start: Long,
        endInclusive: Long,
    ): RangeResponse? {
        var connection: HttpURLConnection? = null
        var keep = false
        try {
            // URI refuserait des caractères que ces URL peuvent contenir.
            @Suppress("DEPRECATION")
            val opened = URL(url).openConnection() as HttpURLConnection
            connection = opened
            connecting = opened
            opened.connectTimeout = TIMEOUT_MS
            opened.readTimeout = TIMEOUT_MS
            headers.forEach { (name, value) -> opened.setRequestProperty(name, value) }
            opened.setRequestProperty("Accept-Encoding", "identity")
            opened.setRequestProperty("Range", "bytes=$start-$endInclusive")
            val status = opened.responseCode
            val total =
                when {
                    status == HttpURLConnection.HTTP_PARTIAL ->
                        opened.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                    // Plage ignorée : acceptable seulement si la réponse tient dans la plage demandée.
                    status == HttpURLConnection.HTTP_OK &&
                        start == 0L &&
                        opened.contentLengthLong in 0..endInclusive + 1 -> opened.contentLengthLong
                    status == RANGE_NOT_SATISFIABLE -> return null
                    status == HttpURLConnection.HTTP_FORBIDDEN ||
                        status == HttpURLConnection.HTTP_NOT_FOUND ||
                        status == HttpURLConnection.HTTP_GONE ->
                        throw StreamReadException(MusicError.STREAM_REFUSED, status)
                    else -> throw StreamReadException(MusicError.SOURCE_FAILURE, status)
                }
            val response = RangeResponse(opened.inputStream, total, opened::disconnect)
            keep = true
            return response
        } catch (e: StreamReadException) {
            throw e
        } catch (_: IOException) {
            throw StreamReadException(MusicError.NO_NETWORK)
        } catch (_: Exception) {
            throw StreamReadException(MusicError.SOURCE_FAILURE)
        } finally {
            connecting = null
            if (!keep) connection?.disconnect()
        }
    }

    private companion object {
        private const val TIMEOUT_MS = 15_000
        private const val RANGE_NOT_SATISFIABLE = 416
        private val requests =
            Executors.newCachedThreadPool { Thread(it, "stream-request").apply { isDaemon = true } }
    }
}
