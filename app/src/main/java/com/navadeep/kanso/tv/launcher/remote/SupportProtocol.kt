package com.navadeep.kanso.tv.launcher.remote

import java.net.Inet4Address
import java.net.InetAddress
import java.security.MessageDigest

/**
 * Pure logic for the remote support status endpoint: which address to bind, the token check and
 * the HTTP request/response handling. No Android dependencies, so it runs in JVM unit tests.
 */
object TailnetAddress {
    /** Tailscale IPv4 addresses are in the CGNAT range 100.64.0.0/10. */
    fun isTailnet(address: InetAddress): Boolean {
        if (address !is Inet4Address) return false
        val b = address.address
        val first = b[0].toInt() and 0xff
        val second = b[1].toInt() and 0xff
        return first == 100 && second in 64..127
    }

    /** The first tailnet address among [addresses], or null. */
    fun find(addresses: Iterable<InetAddress>): InetAddress? = addresses.firstOrNull(::isTailnet)
}

object TokenCheck {
    const val MIN_LENGTH = 16

    /** A token is usable if it is at least [MIN_LENGTH] characters and has no whitespace. */
    fun isConfigured(token: String?): Boolean =
        token != null && token.length >= MIN_LENGTH && token.none { it.isWhitespace() }

    /** Constant-time comparison of the presented bearer token with the configured one. */
    fun matches(configured: String?, presented: String?): Boolean {
        if (!isConfigured(configured) || presented == null) return false
        return MessageDigest.isEqual(
            configured!!.toByteArray(Charsets.UTF_8),
            presented.toByteArray(Charsets.UTF_8),
        )
    }

    /** The token from an `Authorization: Bearer <token>` header, or null. */
    fun bearer(header: String?): String? {
        if (header == null) return null
        val parts = header.trim().split(' ', limit = 2)
        if (parts.size != 2 || !parts[0].equals("Bearer", ignoreCase = true)) return null
        return parts[1].trim().ifEmpty { null }
    }
}

data class HttpRequest(val method: String, val path: String, val headers: Map<String, String>)

data class SupportStatus(
    val deviceName: String,
    val adbTlsPort: Int?,
    /** Whether legacy adb over TCP (port 5555) is listening locally. */
    val legacyAdb5555: Boolean,
    val versionName: String,
    val versionCode: Long,
    val uptimeSeconds: Long,
    val tailscaleIp: String?,
    val wirelessDebugging: Boolean,
) {
    fun toJson(): String = buildString {
        append('{')
        append("\"deviceName\":").append(jsonString(deviceName)).append(',')
        append("\"adbTlsPort\":").append(adbTlsPort?.toString() ?: "null").append(',')
        append("\"legacyAdb5555\":").append(legacyAdb5555).append(',')
        append("\"versionName\":").append(jsonString(versionName)).append(',')
        append("\"versionCode\":").append(versionCode).append(',')
        append("\"uptimeSeconds\":").append(uptimeSeconds).append(',')
        append("\"tailscaleIp\":").append(tailscaleIp?.let(::jsonString) ?: "null").append(',')
        append("\"wirelessDebugging\":").append(wirelessDebugging)
        append('}')
    }
}

fun jsonString(value: String): String = buildString {
    append('"')
    for (c in value) {
        when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c == '\n' -> append("\\n")
            c == '\r' -> append("\\r")
            c == '\t' -> append("\\t")
            c.code < 0x20 -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
    }
    append('"')
}

object SupportHttp {
    const val MAX_HEADER_BYTES = 8 * 1024

    /** Parses the request line and headers. Header names are lower-cased. Returns null if malformed. */
    fun parse(raw: String): HttpRequest? {
        val lines = raw.split("\r\n")
        val requestLine = lines.firstOrNull()?.split(' ') ?: return null
        if (requestLine.size != 3 || !requestLine[2].startsWith("HTTP/")) return null
        val headers = HashMap<String, String>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon <= 0) return null
            headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
        return HttpRequest(requestLine[0], requestLine[1].substringBefore('?'), headers)
    }

    /** Handles one parsed request. Only `GET /status` exists, and only with the right token. */
    fun respond(request: HttpRequest?, token: String?, status: () -> SupportStatus): String {
        if (request == null) return response(400, "Bad Request", "{\"error\":\"bad request\"}")
        if (!TokenCheck.matches(token, TokenCheck.bearer(request.headers["authorization"]))) {
            return response(401, "Unauthorized", "{\"error\":\"unauthorized\"}", "WWW-Authenticate: Bearer\r\n")
        }
        if (request.path != "/status") return response(404, "Not Found", "{\"error\":\"not found\"}")
        if (request.method != "GET") return response(405, "Method Not Allowed", "{\"error\":\"method not allowed\"}", "Allow: GET\r\n")
        return response(200, "OK", status().toJson())
    }

    private fun response(code: Int, reason: String, body: String, extraHeaders: String = ""): String {
        val bytes = body.toByteArray(Charsets.UTF_8).size
        return "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: $bytes\r\n" +
            "Cache-Control: no-store\r\n" +
            extraHeaders +
            "Connection: close\r\n\r\n" +
            body
    }
}
