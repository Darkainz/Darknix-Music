package org.darknix.music.saisie

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.concurrent.thread

/**
 * La petite page web qui reçoit un texte tapé sur un téléphone du même réseau. Elle n'écoute que sur une
 * adresse de [lanAddresses], exige le code porté par [url], et se ferme au premier texte accepté.
 *
 * À ouvrir seulement tant que l'écran qui montre [qr] est visible et l'application au premier plan, puis à
 * fermer avec [close]. Rien n'est journalisé : ni [url], qui contient le code, ni le texte reçu.
 */
class PhoneInputServer private constructor(
    private val socket: ServerSocket,
    address: LanAddress,
    private val page: PhonePage,
    private val limits: Limits,
    private val onText: (String) -> Unit,
) : AutoCloseable {
    private val subnet = address
    private val host = "${address.address.hostAddress}:${socket.localPort}"
    private val path = "/" + newCode()

    /** L'adresse à mettre dans le QR code. */
    val url: String = "http://$host$path"

    val qr: QrMatrix = QrMatrix(url)

    private val lock = Any()
    private val clients = mutableSetOf<Socket>()
    private var isStopped = false

    /** Un texte a été accepté : le code ne sert plus. */
    private var isUsed = false

    @Volatile
    private var isClosedByCaller = false

    private val listener = thread(isDaemon = true, name = "saisie-tv") { listen() }

    /** Faux après [close] ou après le texte accepté. */
    val isOpen: Boolean get() = synchronized(lock) { !isStopped }

    /** Libère le port et coupe les connexions en cours. Peut être appelé plusieurs fois. */
    override fun close() {
        isClosedByCaller = true
        stop(answering = null)
    }

    /** [answering] : la connexion qui finit de répondre, et qu'il ne faut pas couper. */
    private fun stop(answering: Socket?) {
        synchronized(lock) {
            isStopped = true
            socket.closeQuietly()
            clients.filter { it !== answering }.forEach { it.closeQuietly() }
        }
        // Le port n'est vraiment libre qu'une fois l'écoute terminée.
        listener.join(JOIN_MILLIS)
    }

    private fun listen() {
        var failures = 0
        while (true) {
            val client =
                try {
                    socket.accept()
                } catch (e: IOException) {
                    // Une panne passagère ne doit pas laisser à l'écran un QR code mort.
                    if (socket.isClosed || ++failures >= MAX_ACCEPT_FAILURES) break
                    Thread.sleep(ACCEPT_RETRY_MILLIS)
                    continue
                }
            failures = 0
            val isAdmitted =
                synchronized(lock) {
                    !isStopped &&
                        subnet.contains(client.inetAddress) &&
                        clients.size < MAX_CONNECTIONS &&
                        clients.add(client)
                }
            if (!isAdmitted) {
                client.closeQuietly()
                continue
            }
            thread(isDaemon = true, name = "saisie-tv-client") { serve(client) }
        }
        synchronized(lock) {
            isStopped = true
            socket.closeQuietly()
        }
    }

    private fun serve(client: Socket) {
        var text: String? = null
        try {
            text = answer(client)
            if (text != null) stop(answering = client)
        } catch (e: IOException) {
            // Client parti, trop lent ou coupé par la fermeture. Le message n'est pas lu.
        } finally {
            synchronized(lock) { clients.remove(client) }
            client.closeQuietly()
        }
        // Après la réponse : le téléphone a sa confirmation avant que l'écran ne change.
        if (text != null && !isClosedByCaller) onText(text)
    }

    /** Répond à la requête unique de [client] ; rend le texte quand il est accepté. */
    private fun answer(client: Socket): String? {
        val input = BufferedInputStream(DeadlineInput(client, limits))
        return try {
            val head = input.readHead()
            // Le nom d'hôte est vérifié pour qu'aucun autre site ne puisse se faire passer pour la télé.
            if (head.all("host") != listOf(host) || !isPath(head.target)) throw Refusal(404)
            when (head.method) {
                "GET" -> {
                    client.respond(200, page.form())
                    null
                }
                "POST" -> receive(client, input, head)
                else -> throw Refusal(405)
            }
        } catch (e: Refusal) {
            client.respond(e.status)
            input.discard()
            null
        }
    }

    private fun receive(
        client: Socket,
        input: InputStream,
        head: RequestHead,
    ): String? {
        val type =
            head
                .all("content-type")
                .singleOrNull()
                ?.substringBefore(';')
                ?.trim()
        if (!type.equals(FORM_TYPE, ignoreCase = true)) throw Refusal(415)
        val text = formText(input.readBody(head))
        if (text == null) {
            client.respond(400, page.form(isRefused = true))
            return null
        }
        // Un seul texte par code, même si deux arrivent ensemble.
        val isFirst = synchronized(lock) { !isStopped && !isUsed.also { isUsed = true } }
        if (!isFirst) return null
        try {
            client.respond(200, page.confirmation())
        } catch (e: IOException) {
            // Le texte est arrivé : il compte, même si le téléphone n'écoute plus.
        }
        return text
    }

    /** Comparaison à durée constante : la réponse ne dit rien du code. */
    private fun isPath(target: String) =
        MessageDigest.isEqual(target.toByteArray(Charsets.ISO_8859_1), path.toByteArray(Charsets.ISO_8859_1))

    private fun Socket.respond(
        status: Int,
        html: String = "",
    ) {
        val body = html.toByteArray(Charsets.UTF_8)
        val head =
            "HTTP/1.1 $status ${REASONS[status]}\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Connection: close\r\n" +
                "Cache-Control: no-store\r\n" +
                "Referrer-Policy: no-referrer\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'\r\n" +
                "\r\n"
        getOutputStream().write(head.toByteArray(Charsets.ISO_8859_1) + body)
        shutdownOutput()
    }

    /** Lit le reste d'une requête refusée : fermer avec des octets en attente ferait perdre la réponse. */
    private fun InputStream.discard() {
        val buffer = ByteArray(DISCARD_STEP)
        var left = MAX_DISCARDED
        while (left > 0) {
            val count = read(buffer)
            if (count < 0) return
            left -= count
        }
    }

    companion object {
        /** Ouvre la page sur [address] ; null si le système refuse. Lance ses propres fils d'exécution. */
        fun start(
            address: LanAddress,
            page: PhonePage,
            /** Appelé une fois au plus, hors du fil principal. À ignorer si [close] a été demandé entre-temps. */
            onText: (String) -> Unit,
        ): PhoneInputServer? = start(address, page, Limits(), onText = onText)

        internal fun start(
            address: LanAddress,
            page: PhonePage,
            limits: Limits,
            socket: ServerSocket = ServerSocket(),
            onText: (String) -> Unit,
        ): PhoneInputServer? {
            // Jamais toutes les interfaces.
            if (address.address.isAnyLocalAddress) {
                socket.closeQuietly()
                return null
            }
            return try {
                socket.bind(InetSocketAddress(address.address, 0), MAX_CONNECTIONS)
                PhoneInputServer(socket, address, page, limits, onText)
            } catch (e: IOException) {
                socket.closeQuietly()
                null
            }
        }
    }
}

/** 128 bits tirés au sort, écrits en 22 caractères. */
private fun newCode(): String {
    val bytes = ByteArray(CODE_BYTES).also { SecureRandom().nextBytes(it) }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

private fun AutoCloseable.closeQuietly() {
    try {
        close()
    } catch (e: Exception) {
        // Rien à faire d'une fermeture manquée.
    }
}

private val REASONS =
    mapOf(
        200 to "OK",
        400 to "Bad Request",
        404 to "Not Found",
        405 to "Method Not Allowed",
        411 to "Length Required",
        413 to "Content Too Large",
        414 to "URI Too Long",
        415 to "Unsupported Media Type",
        431 to "Request Header Fields Too Large",
    )

private const val FORM_TYPE = "application/x-www-form-urlencoded"
private const val CODE_BYTES = 16
private const val MAX_CONNECTIONS = 4
private const val MAX_ACCEPT_FAILURES = 5
private const val ACCEPT_RETRY_MILLIS = 100L
private const val JOIN_MILLIS = 1_000L
private const val DISCARD_STEP = 1024
private const val MAX_DISCARDED = 64 * 1024
