package win.lorin.tvremote

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.WebSocket
import java.util.concurrent.CompletionStage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.SECONDS

class WebServerTest {
    private val closed = CountDownLatch(1)
    private val server = WebServer(0, "page".toByteArray(), { client, text -> client.send("got $text") }, { closed.countDown() })
    private val http = HttpClient.newHttpClient()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.stop()

    private fun get(path: String) =
        http.send(HttpRequest.newBuilder(URI("http://127.0.0.1:${server.localPort}$path")).build(), BodyHandlers.ofString())

    private fun upgrade(origin: String, host: String = "192.168.1.100:8090"): String = Socket("127.0.0.1", server.localPort).use {
        it.getOutputStream().write(
            ("GET /ws HTTP/1.1\r\nHost: $host\r\nOrigin: $origin\r\nUpgrade: websocket\r\n" +
                "Connection: Upgrade\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n\r\n").toByteArray(),
        )
        val reader = it.getInputStream().bufferedReader()
        generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }.joinToString("\n")
    }

    @Test
    fun servesOnlyThePage() {
        assertEquals("page", get("/").body())
        assertEquals(404, get("/../secret").statusCode())
    }

    @Test
    fun refusesOtherWebsites() {
        assertTrue(upgrade("http://evil.example").startsWith("HTTP/1.1 403"))
        val good = upgrade("http://192.168.1.100:8090")
        assertTrue(good.startsWith("HTTP/1.1 101"))
        assertTrue(good.contains("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=")) // the example in RFC 6455
    }

    /** A website can make its own name lead to the TV. Its page then has the same origin and host. */
    @Test
    fun refusesWebsitesWhoseNameLeadsToTheTv() {
        for (host in listOf("evil.example:8090", "192.168.1.100.evil.example", "1.2.3.4x", "")) {
            assertTrue(host, upgrade("http://$host", host).startsWith("HTTP/1.1 403"))
        }
        for (host in listOf("localhost:8090", "[fe80::1]:8090", "192.168.1.120")) {
            assertTrue(host, upgrade("http://$host", host).startsWith("HTTP/1.1 101"))
        }
    }

    @Test
    fun exchangesMessages() {
        val received = LinkedBlockingQueue<String>()
        val address = "127.0.0.1:${server.localPort}"
        val socket = http.newWebSocketBuilder().header("Origin", "http://$address")
            .buildAsync(URI("ws://$address/ws"), object : WebSocket.Listener {
                private val text = StringBuilder()
                override fun onText(ws: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                    text.append(data)
                    if (last) {
                        received += text.toString()
                        text.clear()
                    }
                    ws.request(1)
                    return null
                }
            }).get(5, SECONDS)
        for (message in listOf("m 1 2", "x Ünïcödé 🎬", "x " + "a".repeat(5000))) {
            socket.sendText(message, true).get(5, SECONDS)
            assertEquals("got $message", received.poll(5, SECONDS))
        }
        socket.abort()
        assertTrue(closed.await(5, SECONDS))
    }
}
