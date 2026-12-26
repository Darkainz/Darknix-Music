package org.darknix.music.source

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.Interceptor
import org.darknix.music.domaine.APP_VERSION
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.PROJECT_URL
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Les versions publiées de l'application. */
interface ReleaseSource {
    /** L'étiquette de la dernière version publiée ; null s'il n'y en a aucune. */
    suspend fun latestTag(): Outcome<String?>
}

/**
 * La dernière version publiée sur GitHub, sans jeton. Seuls le nom, la version et la page de l'application
 * sont envoyés ; rien n'est téléchargé ni journalisé.
 */
class GitHubReleases internal constructor(
    /** Réservé aux tests : répond à la place du réseau. */
    interceptor: Interceptor?,
) : ReleaseSource,
    AutoCloseable {
    constructor() : this(null)

    private val client =
        HttpClient(OkHttp) {
            engine {
                config {
                    callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    interceptor?.let { addInterceptor(it) }
                }
            }
        }

    override suspend fun latestTag(): Outcome<String?> =
        withContext(Dispatchers.Default) {
            try {
                val response =
                    client.get(LATEST_RELEASE) {
                        header(HttpHeaders.UserAgent, "DarknixMusic/$APP_VERSION ($PROJECT_URL)")
                        header(HttpHeaders.Accept, "application/vnd.github+json")
                    }
                when (response.status) {
                    HttpStatusCode.OK -> {
                        val tag = Json.parseToJsonElement(response.bodyAsText()).jsonObject["tag_name"]
                        val text = (tag as? JsonPrimitive)?.takeIf { it.isString }?.content
                        if (text == null) Outcome.Failure(MusicError.SOURCE_FAILURE) else Outcome.Success(text)
                    }
                    // Aucune version publiée.
                    HttpStatusCode.NotFound -> Outcome.Success(null)
                    else -> Outcome.Failure(MusicError.SOURCE_FAILURE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Outcome.Failure(MusicError.NO_NETWORK)
            } catch (e: Exception) {
                Outcome.Failure(MusicError.SOURCE_FAILURE)
            }
        }

    override fun close() = client.close()
}

private val LATEST_RELEASE =
    "https://api.github.com/repos/${PROJECT_URL.removePrefix("https://github.com/")}/releases/latest"

private const val TIMEOUT_SECONDS = 15L
