package org.darknix.music.source

import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.extraction.StreamAttemptDiagnostic
import com.metrolist.innertubex.extraction.StreamDiagnostics
import com.metrolist.innertubex.extraction.StreamResolveException
import kotlinx.coroutines.test.runTest
import org.darknix.music.domaine.DiagnosticStep
import org.darknix.music.domaine.Diagnostics
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

private const val VIDEO = "dQw4w9WgXcQ"
private const val URL = "https://rr1.googlevideo.com/videoplayback?ip=203.0.113.7&sig=SECRET"

class DiagnosticsTest {
    private val lines = mutableListOf<String>()
    private val diagnostics = Diagnostics { lines += it }

    private fun assertClean() {
        val written = lines.joinToString("\n")
        for (secret in listOf("http:", "https", "googlevideo", "203.0.113", "SECRET", "Bearer", "a search")) {
            assertFalse(secret in written, written)
        }
    }

    @Test
    fun aHostileExceptionLeavesOnlyNamesAndCodes() {
        val report =
            StreamDiagnostics(
                attempts =
                    listOf(
                        StreamAttemptDiagnostic("VISIONOS", URL, URL, "request:IOException"),
                        StreamAttemptDiagnostic(URL, null, URL, "playability:$URL"),
                        StreamAttemptDiagnostic("WEB", null, URL, URL),
                        StreamAttemptDiagnostic("IGNORED", null, URL, "selection:$URL"),
                    ),
                usedAuthenticatedWatchPage = false,
            )
        val error =
            StreamResolveException(
                reason = StreamResolveException.Reason.NETWORK,
                message = "failed for $URL",
                cause = IOException("Bearer SECRET $URL"),
                diagnostics = report,
            )

        diagnostics.logExtractionFailure(VIDEO, error, 42.milliseconds)

        assertEquals(
            listOf(
                "step=client id=$VIDEO client=VISIONOS reason=request+IOException",
                "step=client id=$VIDEO client=? reason=playability",
                "step=client id=$VIDEO client=WEB reason=?",
                "step=extraction id=$VIDEO reason=NETWORK+StreamResolveException+IOException ms=42",
            ),
            lines,
        )
        assertClean()
    }

    @Test
    fun hostileValuesAreReplaced() {
        for (value in listOf(URL, "a search", "203.0.113.7", "2001:db8::1", "x\ny")) {
            diagnostics.log(DiagnosticStep.CLIENT, value, reason = value, client = value, candidate = value)
        }

        assertEquals(setOf("step=client id=? candidate=? client=? reason=?"), lines.toSet())
    }

    @Test
    fun libraryMessagesAreNeverCopied() =
        runTest {
            val library = LibraryDiagnostics(diagnostics)

            fun event(
                message: String,
                details: Map<String, String>,
            ) = InnerTubeLogEvent(InnerTubeLogLevel.WARN, "InnerTube", message, URL, details)

            library.tracking(VIDEO) {
                library.log(event("player failed for $URL", mapOf("exceptionType" to URL)))
                library.log(event("player response decoded", mapOf("client" to "WEB", "elapsedMs" to "7")))
            }

            assertEquals("step=client id=$VIDEO client=WEB reason=decoded ms=7", lines.last())
            assertTrue(lines.first().startsWith("step=library id=$VIDEO client=InnerTube reason=? ms="), lines.first())
            assertClean()
        }
}
