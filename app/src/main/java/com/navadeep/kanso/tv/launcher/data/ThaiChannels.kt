package com.navadeep.kanso.tv.launcher.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A Thai TV channel and its stream URLs, in the order to try them. */
data class ThaiChannel(
    val id: String,
    val name: String,
    val streams: List<String>,
)

/**
 * Reads the Famelack country list (tv/countries/th.json):
 * an array of objects with nanoid, name, sources.streams and isGeoBlocked.
 *
 * Channels flagged isGeoBlocked are kept: the flag describes other regions. Entries without a
 * stream (YouTube-only) are dropped.
 */
object FamelackParser {
    fun parse(json: String): List<ThaiChannel> {
        val root = runCatching { Json.parse(json) }.getOrNull() as? List<*> ?: return emptyList()
        val seen = mutableSetOf<String>()
        return root.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val name = (obj["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val sources = obj["sources"] as? Map<*, *>
            val streams = (sources?.get("streams") as? List<*>).orEmpty()
                .filterIsInstance<String>()
                .map { it.trim() }
                .filter { it.startsWith("https://") || it.startsWith("http://") }
                .distinct()
            if (streams.isEmpty()) return@mapNotNull null
            val id = (obj["nanoid"] as? String)?.takeIf { it.isNotBlank() } ?: name
            if (!seen.add(id)) return@mapNotNull null
            ThaiChannel(id = id, name = name, streams = streams)
        }
    }
}

/** Puts the major channels first, in [MAJORS] order, then everything else by name. */
object ThaiChannelOrder {
    val MAJORS = listOf(
        "Channel 5", "3HD", "One 31", "Workpoint TV", "Thairath TV", "Amarin TV", "Thai PBS",
        "GMM 25", "MONO 29", "MCOT HD", "True4U", "Nation TV", "TNN16", "NBT World", "Channel 7", "Channel 8",
    )

    /** Display name: Channel 5 is Thai TV 5, the channel the old tile played. */
    fun displayName(name: String): String = if (name == "Channel 5") "Thai TV 5" else name

    fun order(channels: List<ThaiChannel>): List<ThaiChannel> {
        val rank = MAJORS.withIndex().associate { it.value.lowercase() to it.index }
        val (major, rest) = channels.partition { it.name.lowercase() in rank }
        return major.sortedBy { rank.getValue(it.name.lowercase()) } + rest.sortedBy { it.name.lowercase() }
    }
}

/** Minimal JSON reader, so parsing is testable on the JVM without the Android org.json stubs. */
internal object Json {
    /** The parsed value, or throws [IllegalArgumentException] / [IndexOutOfBoundsException] on bad input. */
    fun parse(text: String): Any? {
        val r = Reader(text)
        val v = r.value()
        r.skipSpace()
        require(r.atEnd()) { "trailing data" }
        return v
    }

    private class Reader(private val s: String) {
        private var i = 0
        fun atEnd() = i >= s.length
        fun skipSpace() { while (i < s.length && s[i].isWhitespace()) i++ }

        fun value(): Any? {
            skipSpace()
            require(!atEnd()) { "unexpected end" }
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> num()
            }
        }

        private fun obj(): Map<String, Any?> {
            i++
            val m = LinkedHashMap<String, Any?>()
            skipSpace()
            if (s[i] == '}') { i++; return m }
            while (true) {
                skipSpace()
                val k = str()
                skipSpace()
                require(s[i] == ':') { "expected :" }
                i++
                m[k] = value()
                skipSpace()
                when (s[i++]) {
                    ',' -> Unit
                    '}' -> return m
                    else -> throw IllegalArgumentException("expected , or }")
                }
            }
        }

        private fun arr(): List<Any?> {
            i++
            val l = mutableListOf<Any?>()
            skipSpace()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value()
                skipSpace()
                when (s[i++]) {
                    ',' -> Unit
                    ']' -> return l
                    else -> throw IllegalArgumentException("expected , or ]")
                }
            }
        }

        private fun str(): String {
            require(s[i] == '"') { "expected string" }
            i++
            val sb = StringBuilder()
            while (s[i] != '"') {
                val c = s[i++]
                if (c != '\\') { sb.append(c); continue }
                when (val e = s[i++]) {
                    '"', '\\', '/' -> sb.append(e)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    else -> throw IllegalArgumentException("bad escape")
                }
            }
            i++
            return sb.toString()
        }

        private fun literal(word: String, v: Any?): Any? {
            require(s.startsWith(word, i)) { "bad literal" }
            i += word.length
            return v
        }

        private fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            require(i > start) { "unexpected char" }
            return s.substring(start, i).toDouble()
        }
    }
}

/**
 * The Thai channel list: the cached Famelack copy, else the bundled list. [refreshIfStale] fetches a
 * fresh copy when the cache is older than [TTL_MS].
 */
class ThaiChannelRepository(
    private val cacheFile: File,
    private val bundled: () -> String,
    private val fetch: () -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** The list to show right now, without touching the network. */
    fun load(): List<ThaiChannel> {
        val cached = runCatching { if (cacheFile.exists()) FamelackParser.parse(cacheFile.readText()) else emptyList() }
            .getOrDefault(emptyList())
        if (cached.isNotEmpty()) return ThaiChannelOrder.order(cached)
        return ThaiChannelOrder.order(runCatching { FamelackParser.parse(bundled()) }.getOrDefault(emptyList()))
    }

    fun isStale(): Boolean = !cacheFile.exists() || clock() - cacheFile.lastModified() > TTL_MS

    /** Fetches and caches a fresh list. Returns the new ordered list, or null if nothing usable came back. */
    fun refreshIfStale(): List<ThaiChannel>? {
        if (!isStale()) return null
        val body = runCatching { fetch() }.getOrNull() ?: return null
        val parsed = runCatching { FamelackParser.parse(body) }.getOrDefault(emptyList())
        if (parsed.isEmpty()) return null
        runCatching {
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(body)
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(body)
                tmp.delete()
            }
            cacheFile.setLastModified(clock())
        }
        return ThaiChannelOrder.order(parsed)
    }

    companion object {
        const val SOURCE_URL = "https://raw.githubusercontent.com/famelack/famelack-data/main/tv/countries/th.json"
        const val BUNDLED_ASSET = "thai_channels.json"
        const val TTL_MS = 12 * 60 * 60 * 1000L

        fun create(context: Context): ThaiChannelRepository {
            val app = context.applicationContext
            return ThaiChannelRepository(
                cacheFile = File(app.filesDir, "thai_channels_cache.json"),
                bundled = { app.assets.open(BUNDLED_ASSET).bufferedReader().use { it.readText() } },
                fetch = { httpGet(SOURCE_URL) },
            )
        }

        private fun httpGet(url: String): String? {
            val conn = URL(url).openConnection() as HttpURLConnection
            return try {
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                if (conn.responseCode != 200) null else conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
    }
}
