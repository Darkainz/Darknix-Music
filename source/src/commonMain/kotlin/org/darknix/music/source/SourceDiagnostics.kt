package org.darknix.music.source

import com.metrolist.innertubex.InnerTubeHttpException
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.extraction.StreamDiagnostics
import com.metrolist.innertubex.extraction.StreamResolveException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import org.darknix.music.domaine.diagnosticType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Traduit les évènements de la bibliothèque. Ses messages ne sont jamais recopiés : ils servent seulement à
 * reconnaître une étape connue, et seuls des détails précis (client, motif, durée) sont repris.
 */
internal class LibraryDiagnostics(
    private val diagnostics: Diagnostics,
) : InnerTubeLogger {
    private class Extraction(
        val videoId: String,
    ) {
        val start = TimeSource.Monotonic.markNow()
    }

    private val running = MutableStateFlow(emptyList<Extraction>())

    /** Les évènements reçus pendant [call] sont attribués à [videoId] : la bibliothèque ne le dit pas. */
    suspend fun <T> tracking(
        videoId: String,
        call: suspend () -> T,
    ): T {
        val extraction = Extraction(videoId)
        running.update { it + extraction }
        return try {
            call()
        } finally {
            running.update { it - extraction }
        }
    }

    override fun log(event: InnerTubeLogEvent) {
        // Deux extractions en même temps : impossible de savoir à laquelle l'évènement appartient.
        val extraction = running.value.singleOrNull()
        val known = KNOWN_EVENTS[event.message]
        val client = event.details["client"]
        val cause = event.details["exceptionType"] ?: event.details["reason"]
        // « elapsedMs » mesure l'étape ; à défaut, le temps écoulé depuis le début de l'extraction.
        val elapsed = event.details["elapsedMs"]?.toLongOrNull()?.milliseconds ?: extraction?.start?.elapsedNow()
        if (known != null) {
            val (step, reason) = known
            diagnostics.log(
                step,
                extraction?.videoId,
                reason = if (cause == null) reason else "$reason+$cause",
                client = client,
                elapsed = elapsed,
            )
        } else if (event.level == InnerTubeLogLevel.WARN || event.level == InnerTubeLogLevel.ERROR) {
            val level = event.level.name.lowercase()
            diagnostics.log(
                DiagnosticStep.LIBRARY,
                extraction?.videoId,
                reason = if (cause == null) level else "$level+$cause",
                client = event.tag,
                elapsed = elapsed,
            )
        }
    }

    private companion object {
        private val KNOWN_EVENTS: Map<String, Pair<DiagnosticStep, String>> =
            mapOf(
                "watch page cache hit" to (DiagnosticStep.CACHE to "watch_page_hit"),
                "watch page cache unusable" to (DiagnosticStep.CACHE to "watch_page_unusable"),
                "player response reused" to (DiagnosticStep.CACHE to "response_reused"),
                "player request failure reused" to (DiagnosticStep.CACHE to "request_failure_reused"),
                "watch page config ready" to (DiagnosticStep.CONFIG to "watch_page_ready"),
                "embedded config ready" to (DiagnosticStep.CONFIG to "embed_ready"),
                "embedded config unavailable" to (DiagnosticStep.CONFIG to "embed_unavailable"),
                "authenticated watch config unavailable" to (DiagnosticStep.CONFIG to "watch_page_unavailable"),
                "player response decoded" to (DiagnosticStep.CLIENT to "decoded"),
                "player response rejected" to (DiagnosticStep.CLIENT to "rejected"),
                "player response decode failed" to (DiagnosticStep.CLIENT to "decode_failed"),
                "player response missing status" to (DiagnosticStep.CLIENT to "missing_status"),
                "client response unavailable" to (DiagnosticStep.CLIENT to "unavailable"),
                "playback-ready client response" to (DiagnosticStep.CLIENT to "ready"),
                "visitor data requested" to (DiagnosticStep.CLIENT to "visitor_data_requested"),
                "visitor data unavailable" to (DiagnosticStep.CLIENT to "visitor_data_unavailable"),
                "bounded media skipped" to (DiagnosticStep.CLIENT to "bounded_media_skipped"),
                "selected audio candidate unavailable" to (DiagnosticStep.CLIENT to "audio_unavailable"),
                "cipher pass deferred" to (DiagnosticStep.CLIENT to "cipher_deferred"),
                "direct stream selected" to (DiagnosticStep.CLIENT to "selected"),
                "stream selected" to (DiagnosticStep.CLIENT to "selected"),
                "retrying after unusable response" to (DiagnosticStep.RETRY to "unusable_response"),
                "kids fallback attempted" to (DiagnosticStep.RETRY to "kids_fallback"),
            )
    }
}

/** Une ligne par essai de client, avec son issue. Les clients écartés d'office ne sont pas des essais. */
internal fun Diagnostics.logAttempts(
    videoId: String,
    report: StreamDiagnostics?,
) {
    for (attempt in report?.attempts.orEmpty()) {
        if (attempt.outcome.startsWith("selection:")) continue
        // « request:Classe », « playability:STATUT » ; une « response_shape:... » se réduit à son nom.
        val kind = attempt.outcome.substringBefore(':').takeIf { it in OUTCOMES } ?: "?"
        val detail = attempt.outcome.substringAfter(':', "").takeIf { DETAIL.matches(it) }
        log(
            DiagnosticStep.CLIENT,
            videoId,
            reason = if (detail == null) kind else "$kind+$detail",
            client = attempt.clientName,
        )
    }
}

private val OUTCOMES =
    setOf(
        "playable_response",
        "no_playable_response",
        "po_token_unavailable",
        "request_budget_exhausted",
        "response_shape",
        "playability",
        "request",
        "config",
    )

private val DETAIL = Regex("[A-Za-z0-9_]{1,60}")

internal fun Diagnostics.logExtractionFailure(
    videoId: String,
    error: Exception,
    elapsed: Duration,
) {
    val resolve = error as? StreamResolveException
    logAttempts(videoId, resolve?.diagnostics)
    log(
        DiagnosticStep.EXTRACTION,
        videoId,
        reason = if (resolve == null) error.diagnosticType() else "${resolve.reason.name}+${error.diagnosticType()}",
        http = error.httpStatus(),
        elapsed = elapsed,
    )
}

internal fun Throwable.httpStatus(): Int? =
    generateSequence(this) { it.cause }
        .take(MAX_DEPTH)
        .filterIsInstance<InnerTubeHttpException>()
        .firstOrNull()
        ?.status
        ?.value

private const val MAX_DEPTH = 10
