package org.darknix.music.lecteur

import com.sun.net.httpserver.HttpServer
import org.darknix.music.domaine.MusicError
import org.darknix.music.domaine.StreamInfo
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class ChunkedReaderTest {
    private val data = ByteArray(1000) { (it % 251).toByte() }
    private val ranges = mutableListOf<LongRange>()

    /** Sert [data] ; [truncateTo] simule une connexion coupée avant la fin de la plage. */
    private fun fetcher(truncateTo: Int = Int.MAX_VALUE) =
        RangeFetcher { start, end ->
            ranges += start..end
            if (start >= data.size) {
                null
            } else {
                val count = minOf(end + 1 - start, data.size - start, truncateTo.toLong()).toInt()
                RangeResponse(ByteArrayInputStream(data, start.toInt(), count), data.size.toLong()) {}
            }
        }

    private fun ChunkedReader.readAll(): ByteArray {
        val out = mutableListOf<Byte>()
        val buffer = ByteArray(128)
        while (true) {
            val count = read(buffer, 0, buffer.size)
            if (count < 0) return out.toByteArray()
            out.addAll(buffer.copyOf(count).asList())
        }
    }

    @Test
    fun readsTheWholeStreamInBoundedRanges() {
        val reader = ChunkedReader(fetcher(), chunkSize = 300, contentLength = 1000)

        assertContentEquals(data, reader.readAll())
        assertEquals(listOf(0L..299L, 300L..599L, 600L..899L, 900L..999L), ranges)
    }

    @Test
    fun requestsNothingAheadOfWhatIsRead() {
        val reader = ChunkedReader(fetcher(), chunkSize = 300)

        reader.read(ByteArray(10), 0, 10)

        assertEquals(listOf(0L..299L), ranges)
        assertEquals(1000L, reader.length)
    }

    @Test
    fun seeksForwardsAndBackwards() {
        val reader = ChunkedReader(fetcher(), chunkSize = 300, contentLength = 1000)
        reader.read(ByteArray(10), 0, 10)

        assertTrue(reader.seek(700))
        assertContentEquals(data.copyOfRange(700, 1000), reader.readAll())
        assertTrue(reader.seek(5))
        assertContentEquals(data.copyOfRange(5, 1000), reader.readAll())
        assertEquals(700L..999L, ranges[1])
    }

    @Test
    fun rejectsSeeksOutsideTheStream() {
        val reader = ChunkedReader(fetcher(), chunkSize = 300, contentLength = 1000)

        assertFalse(reader.seek(-1))
        assertFalse(reader.seek(1001))
        assertTrue(reader.seek(1000))
        assertEquals(-1, reader.read(ByteArray(1), 0, 1))
    }

    @Test
    fun resumesAfterACutConnection() {
        val reader = ChunkedReader(fetcher(truncateTo = 100), chunkSize = 300, contentLength = 1000)

        assertContentEquals(data, reader.readAll())
        assertEquals(10, ranges.size)
    }

    @Test
    fun failsWhenARangeBringsNothing() {
        val reader = ChunkedReader(fetcher(truncateTo = 0), chunkSize = 300, contentLength = 1000)

        val error = assertFailsWith<StreamReadException> { reader.readAll() }

        assertEquals(MusicError.NO_NETWORK, error.error)
        assertEquals(MusicError.NO_NETWORK, reader.failure)
        assertEquals(1, ranges.size)
    }

    @Test
    fun keepsTheFetchError() {
        val reader = ChunkedReader({ _, _ -> throw StreamReadException(MusicError.STREAM_REFUSED) }, chunkSize = 300)

        assertFailsWith<StreamReadException> { reader.readAll() }

        assertEquals(MusicError.STREAM_REFUSED, reader.failure)
    }

    @Test
    fun aClosedReaderFetchesNothing() {
        val reader = ChunkedReader(fetcher(), chunkSize = 300, contentLength = 1000)
        reader.close()

        assertFailsWith<StreamReadException> { reader.read(ByteArray(1), 0, 1) }
        assertTrue(ranges.isEmpty())
    }

    @Test
    fun sendsHeadersAndRangesOverHttp() {
        val seen = mutableListOf<String>()
        serve(seen) { url ->
            val headers = mapOf("User-Agent" to "essai")
            val reader = StreamInfo(url, "audio/test", headers, chunkSizeBytes = 400).openReader()

            assertContentEquals(data, reader.readAll())
            assertNull(reader.failure)
            assertEquals(listOf("essai bytes=0-399", "essai bytes=400-799", "essai bytes=800-999"), seen)
        }
    }

    @Test
    fun httpFailuresNeverQuoteTheUrl() {
        serve(mutableListOf()) { url ->
            val refused = StreamInfo("$url/refuse?signature=secret", "audio/test").openReader()
            val unreachable = StreamInfo("http://127.0.0.1:1/?signature=secret", "audio/test").openReader()
            val malformed = StreamInfo("secret", "audio/test").openReader()

            listOf(
                refused to MusicError.STREAM_REFUSED,
                unreachable to MusicError.NO_NETWORK,
                malformed to MusicError.NO_NETWORK,
            ).forEach { (reader, expected) ->
                val error = assertFailsWith<StreamReadException> { reader.readAll() }
                assertEquals(expected, error.error)
                assertFalse("secret" in error.stackTraceToString())
                assertNull(error.cause)
            }
        }
    }

    @Test
    fun closeReturnsAtOnceDuringAStalledRead() =
        // Dix octets sur les cent annoncés, puis plus rien.
        stalledServer(
            "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes 0-99/100\r\n" +
                "Content-Length: 100\r\n\r\n0123456789",
        ) { url, _ ->
            val reader = StreamInfo(url, "audio/test").openReader()
            val buffer = ByteArray(10)
            var got = 0
            while (got < 10) got += reader.read(buffer, got, 10 - got)
            // La fermeture du serveur, à la fin, libère ce fil.
            thread(isDaemon = true) { runCatching { reader.read(buffer, 0, 10) } }
            Thread.sleep(500)

            val elapsed = measureTime { reader.close() }

            assertTrue(elapsed < 2.seconds, "close() took $elapsed")
        }

    @Test
    fun closeCancelsAFetchAwaitingHeaders() =
        stalledServer("") { url, client ->
            val reader = StreamInfo(url, "audio/test").openReader()
            var failure: Throwable? = null
            val reading =
                thread(isDaemon = true) {
                    failure = runCatching { reader.read(ByteArray(10), 0, 10) }.exceptionOrNull()
                }
            val socket = client.get(5, TimeUnit.SECONDS)

            reader.close()

            reading.join(3_000)
            assertFalse(reading.isAlive, "the read is still waiting for the headers")
            assertTrue(failure is StreamReadException)
            // La connexion est vraiment coupée : le serveur voit la fin du flux.
            socket.soTimeout = 3_000
            assertEquals(-1, socket.getInputStream().read())
        }

    /** Envoie [answer] à la première requête, puis ne dit plus rien. */
    private fun stalledServer(
        answer: String,
        test: (String, CompletableFuture<Socket>) -> Unit,
    ) {
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val client = CompletableFuture<Socket>()
        thread(isDaemon = true) {
            runCatching {
                val socket = server.accept()
                val request = socket.getInputStream().bufferedReader()
                while (!request.readLine().isNullOrEmpty()) Unit
                socket.getOutputStream().write(answer.toByteArray())
                socket.getOutputStream().flush()
                client.complete(socket)
            }
        }
        try {
            test("http://127.0.0.1:${server.localPort}", client)
        } finally {
            if (client.isDone) client.get().close()
            server.close()
        }
    }

    private fun serve(
        seen: MutableList<String>,
        test: (String) -> Unit,
    ) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")
            seen += exchange.requestHeaders.getFirst("User-Agent") + " " + range
            if (exchange.requestURI.path.endsWith("refuse")) {
                exchange.sendResponseHeaders(403, -1)
            } else {
                val (start, end) = range.removePrefix("bytes=").split('-').map { it.toInt() }
                val last = minOf(end, data.size - 1)
                exchange.responseHeaders.add("Content-Range", "bytes $start-$last/${data.size}")
                exchange.sendResponseHeaders(206, (last - start + 1).toLong())
                exchange.responseBody.write(data, start, last - start + 1)
            }
            exchange.close()
        }
        server.start()
        try {
            test("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }
}
