package org.darknix.music.saisie

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La boucle locale remplace le réseau local : seul un test peut la choisir. */
private val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)) as Inet4Address

private val page = PhonePage("fr", "Chercher sur la télé", "Titre <ou> artiste", "Envoyer", "Envoyé", "Texte refusé")

private class Response(
    val status: Int,
    val headers: String,
    val body: String,
)

private fun PhoneInputServer.connect(from: InetAddress? = null): Socket {
    val uri = URI(url)
    val socket = Socket()
    from?.let { socket.bind(InetSocketAddress(it, 0)) }
    socket.connect(InetSocketAddress(uri.host, uri.port), 2_000)
    socket.soTimeout = 5_000
    return socket
}

private fun Socket.readResponse(): Response? {
    val text = getInputStream().readBytes().toString(Charsets.UTF_8)
    if (text.isEmpty()) return null
    return Response(
        text.substringAfter(' ').substringBefore(' ').toInt(),
        text.substringBefore("\r\n\r\n"),
        text.substringAfter("\r\n\r\n"),
    )
}

private fun PhoneInputServer.send(request: String): Response? =
    connect().use {
        it.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
        it.readResponse()
    }

private val PhoneInputServer.path: String get() = URI(url).path

private val PhoneInputServer.host: String get() = URI(url).authority

private fun PhoneInputServer.get(
    path: String = this.path,
    host: String = this.host,
) = send("GET $path HTTP/1.1\r\nHost: $host\r\n\r\n")!!

private fun PhoneInputServer.post(
    body: String,
    path: String = this.path,
    type: String = "application/x-www-form-urlencoded",
    headers: String = "Content-Length: ${body.length}\r\n",
) = send("POST $path HTTP/1.1\r\nHost: $host\r\nContent-Type: $type\r\n$headers\r\n$body")!!

private fun PhoneInputServer.submit(text: String) = post("t=" + URLEncoder.encode(text, "UTF-8"))

class PhoneInputServerTest {
    private val received = LinkedBlockingQueue<String>()
    private val opened = mutableListOf<PhoneInputServer>()

    private fun server(
        limits: Limits = Limits(),
        prefix: Int = 8,
    ): PhoneInputServer =
        PhoneInputServer
            .start(LanAddress(loopback, prefix), page, limits) { received += it }!!
            .also { opened += it }

    private fun text(): String? = received.poll(2, TimeUnit.SECONDS)

    private fun assertNothingReceived() = assertNull(received.poll(200, TimeUnit.MILLISECONDS))

    @AfterTest
    fun closeAll() = opened.forEach { it.close() }

    @Test
    fun theUrlCarriesTheAddressAndALongCode() {
        val url = URI(server().url)

        assertEquals("http", url.scheme)
        assertEquals("127.0.0.1", url.host)
        assertTrue(Regex("/[A-Za-z0-9_-]{22}").matches(url.path))
    }

    @Test
    fun eachServerHasItsOwnCode() {
        assertNotEquals(server().path, server().path)
    }

    @Test
    fun theFormIsServedWithEscapedTextsAndSafeHeaders() {
        val response = server().get()

        assertEquals(200, response.status)
        assertTrue("<form method=\"post\"" in response.body)
        assertTrue("Chercher sur la télé" in response.body)
        assertTrue("Titre &lt;ou&gt; artiste" in response.body)
        assertTrue("maxlength=\"200\"" in response.body)
        assertTrue("Cache-Control: no-store" in response.headers)
        assertTrue("Referrer-Policy: no-referrer" in response.headers)
        assertTrue("X-Content-Type-Options: nosniff" in response.headers)
        assertTrue("default-src 'none'" in response.headers)
        assertFalse("Access-Control" in response.headers)
    }

    @Test
    fun sentTextIsReceivedOnceThenTheServerCloses() {
        val server = server()

        val response = server.submit("Été & <rock> 🎵")

        assertEquals(200, response.status)
        assertTrue("Envoyé" in response.body)
        assertFalse("rock" in response.body)
        assertEquals("Été & <rock> 🎵", text())
        assertFalse(server.isOpen)
        assertFailsWith<IOException> { server.connect() }
    }

    @Test
    fun oneFailedAcceptDoesNotStopTheListener() {
        val flaky =
            object : ServerSocket() {
                private var hasFailed = false

                override fun accept(): Socket {
                    if (!hasFailed) {
                        hasFailed = true
                        throw IOException("panne passagère")
                    }
                    return super.accept()
                }
            }
        val server =
            PhoneInputServer
                .start(LanAddress(loopback, 8), page, Limits(), flaky) { received += it }!!
                .also { opened += it }

        assertEquals(200, server.submit("encore là")?.status)
        assertEquals("encore là", text())
    }

    @Test
    fun aMissingOrWrongCodeGetsABare404() {
        val server = server()
        val other = server().path

        for (path in listOf("/", other, server.path.dropLast(1), server.path + "x", server.path + "?a=1")) {
            val get = server.get(path)
            assertEquals(404, get.status, path)
            assertEquals("", get.body)
            assertEquals(404, server.post("t=a", path).status, path)
        }
        assertNothingReceived()
        assertTrue(server.isOpen)
    }

    /** Une page d'un autre site qui ferait pointer son nom vers la télé est refusée. */
    @Test
    fun anotherHostNameIsRefused() {
        val server = server()

        assertEquals(404, server.get(host = "example.com").status)
        assertEquals(404, server.send("GET ${server.path} HTTP/1.1\r\n\r\n")!!.status)
    }

    @Test
    fun aClientOutsideTheSubnetIsCutOff() {
        val server = server(prefix = 32)
        val outside = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 2))

        val response =
            try {
                server.connect(outside).use { it.readResponse() }
            } catch (e: IOException) {
                null
            }

        assertNull(response)
        assertEquals(200, server.get().status)
    }

    @Test
    fun textIsLimitedTo200Characters() {
        val server = server()

        val refused = server.submit("a".repeat(201))

        assertEquals(400, refused.status)
        assertTrue("Texte refusé" in refused.body)
        assertNothingReceived()
        // Le code reste valable : on peut corriger.
        assertEquals(200, server.submit("🎵".repeat(200)).status)
        assertEquals("🎵".repeat(200), text())
    }

    @Test
    fun controlCharactersAreRemoved() {
        server().submit("  un\r\ndeux\u0000\u2028trois\t ")

        assertEquals("un  deux  trois", text())
    }

    @Test
    fun blankOrUnreadableTextIsRefused() {
        val server = server()

        for (body in listOf("t=", "t=+%0A+", "autre=a", "t=%", "t=%G1", "t=%C3%28", "t=a&t=b")) {
            assertEquals(400, server.post(body).status, body)
        }
        assertNothingReceived()
    }

    @Test
    fun onlyAFormPostIsAccepted() {
        val server = server()

        assertEquals(415, server.post("{}", type = "application/json").status)
        assertEquals(415, server.post("x", type = "multipart/form-data; boundary=a").status)
        assertEquals(405, server.send("PUT ${server.path} HTTP/1.1\r\nHost: ${server.host}\r\n\r\n")!!.status)
        assertNothingReceived()
    }

    @Test
    fun requestSizesAreLimited() {
        val server = server()
        val path = server.path
        val host = server.host

        assertEquals(414, server.get("/" + "a".repeat(2_000)).status)
        val long = "X-Long: " + "a".repeat(9_000)
        assertEquals(431, server.send("GET $path HTTP/1.1\r\nHost: $host\r\n$long\r\n\r\n")!!.status)
        val many = "X-A: b\r\n".repeat(1_200)
        assertEquals(431, server.send("GET $path HTTP/1.1\r\nHost: $host\r\n$many\r\n")!!.status)
        assertEquals(413, server.post("t=" + "a".repeat(5_000)).status)
        assertNothingReceived()
    }

    @Test
    fun theBodyLengthMustBeDeclaredOnceAndHonestly() {
        val server = server(Limits(readTimeoutMillis = 300, totalTimeoutMillis = 600))

        assertEquals(411, server.post("t=a", headers = "").status)
        assertEquals(400, server.post("t=a", headers = "Content-Length: -1\r\n").status)
        assertEquals(400, server.post("t=a", headers = "Content-Length: trois\r\n").status)
        assertEquals(400, server.post("t=a", headers = "Content-Length: 3\r\nContent-Length: 3\r\n").status)
        assertEquals(400, server.post("t=a", headers = "Transfer-Encoding: chunked\r\n").status)
        // Plus long qu'annoncé par l'envoyeur : la requête incomplète est abandonnée.
        server.connect().use {
            val request =
                "POST ${server.path} HTTP/1.1\r\nHost: ${server.host}\r\n" +
                    "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 50\r\n\r\nt=a"
            it.getOutputStream().write(request.toByteArray())
            assertNull(it.readResponse())
        }
        assertNothingReceived()
    }

    @Test
    fun aSlowClientIsCutOffWithoutBlockingTheOthers() {
        val server = server(Limits(readTimeoutMillis = 400, totalTimeoutMillis = 1_000))
        server.connect().use { slow ->
            val started = System.nanoTime()
            slow.getOutputStream().write("GET ".toByteArray())

            assertEquals(200, server.get().status)

            // Un octet de temps en temps : le délai de lecture ne suffit pas, le délai total coupe.
            assertFailsWith<IOException> {
                repeat(100) {
                    Thread.sleep(100)
                    slow.getOutputStream().write('a'.code)
                }
            }
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 5_000)
        }
    }

    @Test
    fun simultaneousConnectionsAreLimited() {
        val server = server()
        val idle = List(4) { server.connect() }
        try {
            val extra =
                try {
                    server.connect().use { it.readResponse() }
                } catch (e: IOException) {
                    null
                }
            assertNull(extra)
        } finally {
            idle.forEach { it.close() }
        }
    }

    @Test
    fun closingFreesThePortAndCutsOpenConnections() {
        val server = server()
        val port = URI(server.url).port
        server.connect().use { open ->
            server.close()
            server.close()

            assertFalse(server.isOpen)
            val rest =
                try {
                    open.getInputStream().read()
                } catch (e: IOException) {
                    -1
                }
            assertEquals(-1, rest)
        }
        assertFailsWith<IOException> { server.connect() }
        ServerSocket(port, 1, loopback).close()
        assertNothingReceived()
    }

    @Test
    fun noServerWhenTheAddressCannotBeBound() {
        // Une adresse de documentation : aucune machine ne la porte.
        val elsewhere = InetAddress.getByAddress(byteArrayOf(192.toByte(), 0, 2, 1)) as Inet4Address

        assertNull(PhoneInputServer.start(LanAddress(elsewhere, 24), page) {})
    }

    @Test
    fun theWildcardAddressIsNeverBound() {
        val any = InetAddress.getByAddress(ByteArray(4)) as Inet4Address

        assertNull(PhoneInputServer.start(LanAddress(any, 24), page) {})
    }

    @Test
    fun theQrCodeReadsBackAsTheUrl() {
        val server = server()

        assertEquals(server.url, decode(server.qr))
    }

    /** Dessine la matrice comme le fera l'écran : noir sur blanc avec une marge de quatre modules. */
    private fun decode(qr: QrMatrix): String {
        val scale = 4
        val margin = 4
        val width = (qr.size + 2 * margin) * scale
        val pixels =
            IntArray(width * width) {
                val x = it % width / scale - margin
                val y = it / width / scale - margin
                if (x in 0 until qr.size && y in 0 until qr.size && qr[x, y]) 0 else 0xffffff
            }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, width, pixels)))
        return QRCodeReader().decode(bitmap).text
    }
}
