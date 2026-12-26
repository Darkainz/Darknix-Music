package org.darknix.music.saisie

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.concurrent.TimeUnit

/** Délais d'une connexion : entre deux lectures, et en tout (contre un envoi au compte-gouttes). */
internal class Limits(
    val readTimeoutMillis: Int = 5_000,
    val totalTimeoutMillis: Int = 10_000,
)

/** Requête refusée avec ce code de réponse. */
internal class Refusal(
    val status: Int,
) : Exception()

/** La ligne de requête et les en-têtes ; les noms sont en minuscules. */
internal class RequestHead(
    val method: String,
    val target: String,
    private val headers: Map<String, List<String>>,
) {
    fun all(name: String): List<String> = headers[name].orEmpty()
}

/** Ce que le client envoie, jamais au-delà du délai total. */
internal class DeadlineInput(
    private val socket: Socket,
    private val limits: Limits,
) : InputStream() {
    private val input = socket.getInputStream()
    private val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limits.totalTimeoutMillis.toLong())

    override fun read(): Int {
        val byte = ByteArray(1)
        return if (read(byte, 0, 1) < 0) -1 else byte[0].toInt() and 0xff
    }

    override fun read(
        b: ByteArray,
        off: Int,
        len: Int,
    ): Int {
        val remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
        if (remaining <= 0) throw SocketTimeoutException()
        socket.soTimeout = minOf(remaining, limits.readTimeoutMillis.toLong()).toInt()
        return input.read(b, off, len)
    }
}

internal fun InputStream.readHead(): RequestHead {
    val requestLine = readLine(MAX_REQUEST_LINE, tooLong = 414)
    val parts = requestLine.split(' ')
    if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) throw Refusal(400)
    val headers = mutableMapOf<String, MutableList<String>>()
    var left = MAX_HEADERS
    while (true) {
        val line = readLine(left, tooLong = 431)
        if (line.isEmpty()) return RequestHead(parts[0], parts[1], headers)
        // Fin de ligne comprise.
        left -= line.length + 2
        if (left < 0) throw Refusal(431)
        val colon = line.indexOf(':')
        if (colon <= 0) throw Refusal(400)
        headers.getOrPut(line.substring(0, colon).lowercase()) { mutableListOf() } += line.substring(colon + 1).trim()
    }
}

/** Une ligne d'au plus [max] octets, fin de ligne non comprise. */
private fun InputStream.readLine(
    max: Int,
    tooLong: Int,
): String {
    val line = StringBuilder()
    while (true) {
        val byte = read()
        if (byte < 0) throw EOFException()
        if (byte == '\n'.code) return line.toString().removeSuffix("\r")
        if (line.length > max) throw Refusal(tooLong)
        line.append(byte.toChar())
    }
}

/** Le corps annoncé par `Content-Length`, seul moyen accepté d'en donner la taille. */
internal fun InputStream.readBody(head: RequestHead): ByteArray {
    if (head.all("transfer-encoding").isNotEmpty()) throw Refusal(400)
    val lengths = head.all("content-length")
    if (lengths.isEmpty()) throw Refusal(411)
    val declared = lengths.singleOrNull()?.takeIf { value -> value.all { it in '0'..'9' } }
    val length = declared?.toLongOrNull() ?: throw Refusal(400)
    if (length > MAX_BODY) throw Refusal(413)
    val body = ByteArray(length.toInt())
    var done = 0
    while (done < body.size) {
        val count = read(body, done, body.size - done)
        if (count < 0) throw EOFException()
        done += count
    }
    return body
}

/**
 * Le texte du champ `t` d'un formulaire : caractères de contrôle et sauts de ligne remplacés par des espaces,
 * puis rogné. Null s'il manque, est répété, illisible, vide ou trop long.
 */
internal fun formText(body: ByteArray): String? {
    val value =
        String(body, Charsets.ISO_8859_1)
            .split('&')
            .filter { it.substringBefore('=') == "t" }
            .singleOrNull()
            ?.substringAfter('=', "")
            ?: return null
    val text = decode(value)?.map { if (it.isISOControl() || it in LINE_BREAKS) ' ' else it } ?: return null
    return text
        .joinToString("")
        .trim()
        .takeIf { it.isNotEmpty() && it.codePointCount(0, it.length) <= MAX_CHARACTERS }
}

/** Décodage strict : `URLDecoder` accepte de l'UTF-8 invalide. Chaque caractère de [value] est un octet. */
private fun decode(value: String): String? {
    val bytes = ByteArrayOutputStream(value.length)
    var i = 0
    while (i < value.length) {
        when (val c = value[i]) {
            '+' -> bytes.write(' '.code)
            '%' -> {
                if (i + 2 >= value.length) return null
                val high = value[i + 1].digitToIntOrNull(16) ?: return null
                val low = value[i + 2].digitToIntOrNull(16) ?: return null
                bytes.write(high * 16 + low)
                i += 2
            }
            else -> bytes.write(c.code)
        }
        i++
    }
    return try {
        // Un décodeur neuf refuse ce qui est invalide au lieu de le remplacer.
        Charsets.UTF_8
            .newDecoder()
            .decode(ByteBuffer.wrap(bytes.toByteArray()))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }
}

/** Séparateurs de ligne et de paragraphe d'Unicode, qui ne sont pas des caractères de contrôle. */
private val LINE_BREAKS = charArrayOf('\u2028', '\u2029')

private const val MAX_REQUEST_LINE = 1024
private const val MAX_HEADERS = 8 * 1024
private const val MAX_BODY = 4 * 1024
