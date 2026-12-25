package com.navadeep.kanso.tv.launcher.remote

import android.util.Log
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * Tiny read-only HTTP server bound to one address (the tailnet address) and port.
 * One request per connection; see [SupportHttp] for routing and the token check.
 */
class StatusServer(
    private val address: InetAddress,
    private val port: Int,
    private val token: () -> String?,
    private val status: () -> SupportStatus,
) {
    private var server: ServerSocket? = null
    private val workers = Executors.newFixedThreadPool(2) { r -> Thread(r, "heim-support-worker").apply { isDaemon = true } }

    val boundAddress: InetAddress get() = address
    val boundPort: Int get() = port

    fun start() {
        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(address, port))
        server = socket
        Thread({ acceptLoop(socket) }, "heim-support-accept").apply { isDaemon = true }.start()
        Log.i(RemoteSupport.TAG, "Status endpoint listening on ${address.hostAddress}:$port")
    }

    fun stop() {
        runCatching { server?.close() }
        server = null
        workers.shutdownNow()
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (e: Exception) {
                break
            }
            runCatching { workers.execute { handle(client) } }.onFailure { runCatching { client.close() } }
        }
    }

    private fun handle(client: Socket) {
        client.use { c ->
            runCatching {
                c.soTimeout = 5_000
                val raw = readHeaders(c)
                val body = SupportHttp.respond(raw?.let(SupportHttp::parse), token(), status)
                c.getOutputStream().apply {
                    write(body.toByteArray(Charsets.UTF_8))
                    flush()
                }
            }
        }
    }

    /** Reads until the end of the headers, or null if the client sends too much. */
    private fun readHeaders(client: Socket): String? {
        val input = client.getInputStream()
        val out = ByteArrayOutputStream()
        var matched = 0
        val end = byteArrayOf(13, 10, 13, 10)
        while (out.size() < SupportHttp.MAX_HEADER_BYTES) {
            val b = input.read()
            if (b < 0) break
            out.write(b)
            matched = if (b.toByte() == end[matched]) matched + 1 else if (b == 13) 1 else 0
            if (matched == 4) return out.toString("UTF-8")
        }
        return if (out.size() == 0) null else out.toString("UTF-8")
    }
}
