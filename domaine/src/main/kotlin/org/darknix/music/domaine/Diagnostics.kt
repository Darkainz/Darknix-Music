package org.darknix.music.domaine

import kotlin.time.Duration

enum class DiagnosticStep {
    REQUEST,
    CACHE,
    CONFIG,
    EXTRACTION,
    CLIENT,
    LIBRARY,
    RETRY,
    SEARCH,
    CANDIDATE,
    RESULT,
    MEDIA,
    ENGINE,
    SKIP,
    STOP,
}

/**
 * Journal de diagnostic d'un flux : une ligne par étape. [sink] nul : rien n'est écrit.
 * Aucune URL, aucun message d'exception, en-tête, jeton, adresse ni texte saisi ne doit y entrer : les
 * identifiants doivent avoir la forme d'un identifiant de vidéo et les autres valeurs celle d'un nom de
 * code (ni point, ni barre, ni espace, ni deux-points), sinon « ? » les remplace.
 */
class Diagnostics(
    private val sink: ((String) -> Unit)?,
) {
    val isEnabled: Boolean get() = sink != null

    fun log(
        step: DiagnosticStep,
        videoId: String?,
        reason: String? = null,
        client: String? = null,
        candidate: String? = null,
        http: Int? = null,
        elapsed: Duration? = null,
    ) {
        val write = sink ?: return
        write(
            buildString {
                append("step=").append(step.name.lowercase())
                append(" id=").append(videoId.videoId())
                if (candidate != null) append(" candidate=").append(candidate.videoId())
                if (client != null) append(" client=").append(client.code())
                if (reason != null) append(" reason=").append(reason.code())
                if (http != null && http in HTTP_STATUSES) append(" http=").append(http)
                if (elapsed != null) append(" ms=").append(elapsed.inWholeMilliseconds)
            },
        )
    }

    private fun String?.videoId() = if (this != null && VIDEO_ID.matches(this)) this else "?"

    private fun String.code() = if (CODE.matches(this)) this else "?"

    companion object {
        val NONE = Diagnostics(null)

        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        private val CODE = Regex("[A-Za-z0-9_+-]{1,120}")
        private val HTTP_STATUSES = 100..599
    }
}

/** Les seuls noms de classe de l'exception et de ses causes : leurs messages ne sont jamais lus. */
fun Throwable.diagnosticType(): String =
    generateSequence(this) { it.cause }
        .take(MAX_TYPES)
        .joinToString("+") { it::class.simpleName ?: "Exception" }

private const val MAX_TYPES = 3
