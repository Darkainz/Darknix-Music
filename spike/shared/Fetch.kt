// Essai jetable : obtient le flux audio d'un titre et le télécharge en entier.
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import java.io.File

suspend fun fetchTrack(videoId: String, target: File, log: (String) -> Unit) {
    val httpClient = HttpClient(OkHttp)
    val client = InnerTube(httpClient = httpClient)
    try {
        val configStore = RemotePlayerConfigStore(
            httpClient = client.httpClient,
            repository = PlayerConfigRepository.disabled(),
        )
        val cipher = YouTubeCipherService(client.httpClient, configStore)
        val extractor = InnerTubeExtractor(
            configParser = YtConfigParserImpl(client.httpClient, client, configStore, cipherService = cipher),
            cipherService = cipher,
            innerTube = client,
        )
        // Flux direct uniquement : ni SABR ni HLS dans ce premier essai.
        val stream = extractor.extract(
            videoId = videoId,
            hints = ContentHints(wantVideo = false).withStreamCapabilities(allowHls = false, allowSabr = false),
            audioQuality = AudioQuality.HIGH,
        ) ?: error("aucun flux direct pour $videoId")
        log("flux: client=${stream.clientName} itag=${stream.itag} ${stream.mimeType} taille=${stream.contentLengthBytes}")
        download(httpClient, stream, target, log)
    } finally {
        client.close()
        httpClient.close()
    }
}

// Par morceaux : YouTube refuse souvent les requêtes sans plage bornée.
private suspend fun download(http: HttpClient, stream: ExtractedStream, target: File, log: (String) -> Unit) {
    val total = stream.contentLengthBytes ?: error("taille inconnue")
    val chunk = stream.rangeChunkSizeBytes.takeIf { it > 0 } ?: (512 * 1024L)
    var position = 0L
    target.outputStream().use { out ->
        while (position < total) {
            val end = minOf(position + chunk, total) - 1
            val response = http.get(stream.audioUrl) {
                stream.headers.forEach { (name, value) -> header(name, value) }
                header(HttpHeaders.Range, "bytes=$position-$end")
            }
            check(response.status.value in 200..299) { "HTTP ${response.status.value} à l'octet $position sur $total" }
            val bytes = response.bodyAsBytes()
            check(bytes.isNotEmpty()) { "réponse vide à l'octet $position" }
            out.write(bytes)
            position += bytes.size
        }
    }
    log("téléchargé: $position octets sur $total")
}
