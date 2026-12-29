package win.lorin.tvremote

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Serves the remote page at / and its WebSocket at /ws. Nothing else. */
class WebServer(
    private val port: Int,
    private val page: ByteArray,
    private val onMessage: (Client, String) -> Unit,
    private val onClosed: (Client) -> Unit,
) {
    private var server: ServerSocket? = null
    private val sockets: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    val localPort: Int get() = server?.localPort ?: -1

    fun start() {
        val s = ServerSocket()
        s.reuseAddress = true
        try {
            s.bind(InetSocketAddress(port))
        } catch (e: IOException) {
            s.close()
            throw e
        }
        server = s
        thread(name = "remote-accept", isDaemon = true) {
            while (!s.isClosed) {
                val socket = try {
                    s.accept()
                } catch (_: IOException) {
                    continue
                }
                if (sockets.size >= MAX_CONNECTIONS) {
                    socket.close()
                    continue
                }
                sockets += socket
                thread(name = "remote-client", isDaemon = true) {
                    try {
                        socket.use(::serve)
                    } catch (_: IOException) {
                        // The phone went away; it reconnects by itself.
                    } finally {
                        sockets -= socket
                    }
                }
            }
        }
    }

    fun stop() {
        server?.close()
        for (socket in sockets) runCatching { socket.close() }
    }

    private fun serve(socket: Socket) {
        socket.tcpNoDelay = true // small mouse messages must not wait to be batched
        socket.soTimeout = HEADER_TIMEOUT_MS
        val input = BufferedInputStream(socket.getInputStream())
        val request = readLine(input).split(' ')
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input)
            if (line.isEmpty()) break
            if (headers.size >= 64) return
            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':', "").trim()
        }
        if (request.size < 2 || request[0] != "GET") return respond(socket, "405 Method Not Allowed")
        when (request[1].substringBefore('?')) {
            "/" -> respond(socket, "200 OK", page)
            "/ws" -> webSocket(socket, input, headers)
            else -> respond(socket, "404 Not Found")
        }
    }

    private fun respond(socket: Socket, status: String, body: ByteArray = status.toByteArray()) {
        val type = if (status.startsWith("200")) "text/html" else "text/plain"
        val head = "HTTP/1.1 $status\r\n" +
            "Content-Type: $type; charset=utf-8\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Referrer-Policy: no-referrer\r\n" +
            "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; " +
            "script-src 'unsafe-inline'; img-src data:; connect-src 'self' ws:; frame-ancestors 'none'\r\n" +
            "Connection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(head.toByteArray() + body)
            flush()
        }
    }

    private fun webSocket(socket: Socket, input: InputStream, headers: Map<String, String>) {
        val key = headers["sec-websocket-key"]
        // Other websites open in a browser on this network must not be able to reach the TV. One could point its own
        // name at the TV's address, so only plain addresses count as the TV's page.
        val host = headers["host"].orEmpty()
        val ownPage = headers["origin"] == "http://$host" && plainAddress.matches(host)
        if (key == null || !ownPage) return respond(socket, "403 Forbidden")
        val accept = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).toByteArray()),
        )
        socket.getOutputStream().write(
            ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\n" +
                "Connection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n").toByteArray(),
        )
        socket.soTimeout = IDLE_TIMEOUT_MS
        val client = Client(socket)
        try {
            readFrames(client, DataInputStream(input))
        } finally {
            onClosed(client)
        }
    }

    private fun readFrames(client: Client, input: DataInputStream) {
        while (true) {
            val first = input.readUnsignedByte()
            val second = input.readUnsignedByte()
            val length = when (val short = second and 0x7F) {
                126 -> input.readUnsignedShort()
                127 -> return // far larger than anything the page sends
                else -> short
            }
            val finished = first and 0x80 != 0
            val masked = second and 0x80 != 0
            if (!finished || !masked || length > MAX_MESSAGE) return
            val mask = ByteArray(4).also(input::readFully)
            val data = ByteArray(length).also(input::readFully)
            for (i in data.indices) data[i] = (data[i].toInt() xor mask[i and 3].toInt()).toByte()
            when (first and 0x0F) {
                TEXT -> onMessage(client, String(data, Charsets.UTF_8))
                CLOSE -> return
                PING -> client.frame(PONG, data)
            }
        }
    }

    private fun readLine(input: InputStream): String {
        val line = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) throw IOException("closed")
            if (c == '\n'.code) return line.toString().trimEnd('\r')
            if (line.length >= 4096) throw IOException("line too long")
            line.append(c.toChar())
        }
    }

    class Client internal constructor(private val socket: Socket) {
        @Volatile
        var paired = false

        /** Must not be called on Android's main thread. */
        fun send(text: String) = frame(TEXT, text.toByteArray())

        fun close() = runCatching { socket.close() }

        @Synchronized
        internal fun frame(opcode: Int, data: ByteArray) {
            val head = if (data.size < 126) {
                byteArrayOf((0x80 or opcode).toByte(), data.size.toByte())
            } else {
                byteArrayOf((0x80 or opcode).toByte(), 126, (data.size shr 8).toByte(), data.size.toByte())
            }
            socket.getOutputStream().write(head + data)
        }
    }

    private companion object {
        val plainAddress = Regex("""(localhost|\d{1,3}(\.\d{1,3}){3}|\[[0-9a-fA-F:.]+])(:\d{1,5})?""")
        const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        const val TEXT = 1
        const val CLOSE = 8
        const val PING = 9
        const val PONG = 10
        const val MAX_MESSAGE = 16 * 1024
        const val MAX_CONNECTIONS = 16
        const val HEADER_TIMEOUT_MS = 5_000
        const val IDLE_TIMEOUT_MS = 20_000 // the page sends something at least every 5 s
    }
}
