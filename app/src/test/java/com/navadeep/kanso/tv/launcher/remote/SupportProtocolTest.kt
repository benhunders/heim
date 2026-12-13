package com.navadeep.kanso.tv.launcher.remote

import java.net.InetAddress
import java.net.Socket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportProtocolTest {
    private fun ip(s: String) = InetAddress.getByName(s)

    @Test
    fun tailnetRangeIsCgnatSlash10() {
        assertTrue(TailnetAddress.isTailnet(ip("100.64.0.0")))
        assertTrue(TailnetAddress.isTailnet(ip("100.101.102.103")))
        assertTrue(TailnetAddress.isTailnet(ip("100.127.255.255")))
        assertFalse(TailnetAddress.isTailnet(ip("100.63.255.255")))
        assertFalse(TailnetAddress.isTailnet(ip("100.128.0.0")))
        assertFalse(TailnetAddress.isTailnet(ip("192.168.1.10")))
        assertFalse(TailnetAddress.isTailnet(ip("10.0.0.5")))
        assertFalse(TailnetAddress.isTailnet(ip("fd7a:115c:a1e0::1")))
        assertEquals(ip("100.90.0.7"), TailnetAddress.find(listOf(ip("192.168.1.2"), ip("100.90.0.7"))))
        assertNull(TailnetAddress.find(listOf(ip("192.168.1.2"), ip("127.0.0.1"))))
    }

    private val token = "0123456789abcdef0123"

    @Test
    fun tokenComparison() {
        assertTrue(TokenCheck.matches(token, token))
        assertFalse(TokenCheck.matches(token, token + "x"))
        assertFalse(TokenCheck.matches(token, token.dropLast(1)))
        assertFalse(TokenCheck.matches(token, null))
        assertFalse(TokenCheck.matches(null, token))
        // Too short or blank tokens never match, so an unset token keeps the server off.
        assertFalse(TokenCheck.matches("short", "short"))
        assertFalse(TokenCheck.isConfigured(""))
        assertFalse(TokenCheck.isConfigured("0123456789abcdef 123"))
        assertEquals(token, TokenCheck.bearer("Bearer $token"))
        assertEquals(token, TokenCheck.bearer("bearer $token"))
        assertNull(TokenCheck.bearer("Basic $token"))
        assertNull(TokenCheck.bearer(null))
    }

    private val status = SupportStatus(
        deviceName = "Living \"room\"",
        adbTlsPort = 37123,
        legacyAdb5555 = true,
        versionName = "1.5",
        versionCode = 6,
        uptimeSeconds = 1234,
        tailscaleIp = "100.90.0.7",
        wirelessDebugging = true,
    )

    @Test
    fun statusJson() {
        assertEquals(
            "{\"deviceName\":\"Living \\\"room\\\"\",\"adbTlsPort\":37123,\"legacyAdb5555\":true," +
                "\"versionName\":\"1.5\",\"versionCode\":6,\"uptimeSeconds\":1234," +
                "\"tailscaleIp\":\"100.90.0.7\",\"wirelessDebugging\":true}",
            status.toJson(),
        )
        assertTrue(status.copy(adbTlsPort = null, tailscaleIp = null).toJson().contains("\"adbTlsPort\":null"))
    }

    private fun request(method: String, path: String, auth: String? = null) =
        "$method $path HTTP/1.1\r\nHost: box.ts.net:8765\r\n" + (auth?.let { "Authorization: $it\r\n" } ?: "") + "\r\n"

    @Test
    fun handlerRoutingAndAuth() {
        fun respond(raw: String) = SupportHttp.respond(SupportHttp.parse(raw), token) { status }
        assertTrue(respond(request("GET", "/status", "Bearer $token")).startsWith("HTTP/1.1 200 OK"))
        assertTrue(respond(request("GET", "/status?x=1", "Bearer $token")).contains("\"legacyAdb5555\":true"))
        assertTrue(respond(request("GET", "/status")).startsWith("HTTP/1.1 401"))
        assertTrue(respond(request("GET", "/status", "Bearer wrong-token-wrong-token")).startsWith("HTTP/1.1 401"))
        assertTrue(respond(request("GET", "/other", "Bearer $token")).startsWith("HTTP/1.1 404"))
        assertTrue(respond(request("POST", "/status", "Bearer $token")).startsWith("HTTP/1.1 405"))
        assertTrue(SupportHttp.respond(null, token) { status }.startsWith("HTTP/1.1 400"))
        // No configured token: nothing is authorized.
        assertTrue(SupportHttp.respond(SupportHttp.parse(request("GET", "/status", "Bearer $token")), null) { status }.startsWith("HTTP/1.1 401"))
    }

    @Test
    fun serverOverPlainTcpOnLoopback() {
        val server = StatusServer(ip("127.0.0.1"), 0.let { freePort() }, token = { token }, status = { status })
        server.start()
        try {
            val ok = exchange(server.boundPort, request("GET", "/status", "Bearer $token"))
            assertTrue(ok, ok.startsWith("HTTP/1.1 200 OK"))
            assertTrue(ok.endsWith(status.toJson()))
            val denied = exchange(server.boundPort, request("GET", "/status"))
            assertTrue(denied.startsWith("HTTP/1.1 401"))
        } finally {
            server.stop()
        }
    }

    private fun freePort(): Int = java.net.ServerSocket(0).use { it.localPort }

    private fun exchange(port: Int, raw: String): String = Socket("127.0.0.1", port).use { s ->
        s.soTimeout = 5_000
        s.getOutputStream().apply { write(raw.toByteArray()); flush() }
        s.getInputStream().readBytes().toString(Charsets.UTF_8)
    }
}
