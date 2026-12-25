package com.navadeep.kanso.tv.launcher.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThaiChannelsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val famelack = """[
        {"nanoid":"s3","name":"3HD","sources":{"streams":["https://streams.example.com/3hd/playlist.m3u8"]}},
        {"nanoid":"s5","name":"Channel 5","sources":{"streams":["https://streams.example.com/channel5/master.m3u8","https://backup.example.com/channel5/playlist.m3u8"]}},
        {"nanoid":"sz","name":"Zeta TV","sources":{"streams":["https://streams.example.com/zeta/playlist.m3u8"]}},
        {"nanoid":"sa","name":"Alpha TV","sources":{"streams":["https://streams.example.com/alpha/playlist.m3u8"]},"isGeoBlocked":true},
        {"nanoid":"sy","name":"YouTube Only Channel","sources":{"streams":[]}}
    ]"""
    private val bundled = File("src/main/assets/thai_channels.json").readText()

    @Test
    fun parsesFamelackFormatList() {
        val channels = FamelackParser.parse(famelack)
        assertEquals(4, channels.size)
        val ch5 = channels.first { it.name == "Channel 5" }
        assertEquals(
            listOf(
                "https://streams.example.com/channel5/master.m3u8",
                "https://backup.example.com/channel5/playlist.m3u8",
            ),
            ch5.streams,
        )
        assertEquals(1, channels.first { it.name == "3HD" }.streams.size)
        assertFalse(channels.any { it.name == "YouTube Only Channel" })
    }

    @Test
    fun keepsGeoBlockedFlaggedChannels() {
        val names = FamelackParser.parse(famelack).map { it.name }
        assertTrue("Alpha TV" in names)
    }

    @Test
    fun dropsEntriesWithoutUsableStreamsAndDuplicates() {
        val json = """
            [
              {"nanoid":"a","name":"Good","sources":{"streams":["https://x/a.m3u8","https://x/a.m3u8","ftp://x/b"]}},
              {"nanoid":"a","name":"Duplicate id","sources":{"streams":["https://x/c.m3u8"]}},
              {"nanoid":"b","name":"YouTube only","sources":{"youtube":["abc"]}},
              {"nanoid":"c","name":"","sources":{"streams":["https://x/d.m3u8"]}},
              {"nanoid":"d","name":"No sources"},
              "junk"
            ]
        """.trimIndent()
        val channels = FamelackParser.parse(json)
        assertEquals(listOf("Good"), channels.map { it.name })
        assertEquals(listOf("https://x/a.m3u8"), channels[0].streams)
    }

    @Test
    fun badJsonGivesEmptyList() {
        assertEquals(emptyList<ThaiChannel>(), FamelackParser.parse(""))
        assertEquals(emptyList<ThaiChannel>(), FamelackParser.parse("{not json"))
        assertEquals(emptyList<ThaiChannel>(), FamelackParser.parse("{\"a\":1}"))
        assertEquals(emptyList<ThaiChannel>(), FamelackParser.parse("[{\"name\":\"x\"}"))
    }

    @Test
    fun jsonReaderHandlesEscapesAndUnicode() {
        val v = Json.parse("""{"a":"x\"y\u0e01\n","b":[1,-2.5e3,true,null]}""") as Map<*, *>
        assertEquals("x\"y\u0E01\n", v["a"])
        assertEquals(listOf(1.0, -2500.0, true, null), v["b"])
    }

    @Test
    fun majorsComeFirstThenTheRestByName() {
        val ordered = ThaiChannelOrder.order(FamelackParser.parse(famelack))
        assertEquals(listOf("Channel 5", "3HD"), ordered.take(2).map { it.name })
        val rest = ordered.drop(ThaiChannelOrder.MAJORS.size).map { it.name.lowercase() }
        assertEquals(rest.sorted(), rest)
        assertEquals(4, ordered.size)
        assertEquals("Thai TV 5", ThaiChannelOrder.displayName("Channel 5"))
        assertEquals("3HD", ThaiChannelOrder.displayName("3HD"))
    }

    @Test
    fun bundledListIsInDisplayOrder() {
        val channels = FamelackParser.parse(bundled)
        assertEquals(4, channels.size)
        assertEquals(channels, ThaiChannelOrder.order(channels))
        assertEquals("Channel 5", channels.first().name)
    }

    private fun repo(
        cache: File,
        fetch: () -> String?,
        now: () -> Long = System::currentTimeMillis,
    ) = ThaiChannelRepository(cache, { bundled }, fetch, now)

    @Test
    fun withoutCacheLoadsBundledList() {
        val r = repo(File(tmp.root, "cache.json"), { null })
        val list = r.load()
        assertEquals(4, list.size)
        assertEquals("Channel 5", list.first().name)
        assertTrue(r.isStale())
    }

    @Test
    fun failedOrGarbageFetchKeepsCurrentListAndNoCache() {
        val cache = File(tmp.root, "cache.json")
        assertNull(repo(cache, { null }).refreshIfStale())
        assertNull(repo(cache, { "garbage" }).refreshIfStale())
        assertNull(repo(cache, { throw java.io.IOException("offline") }).refreshIfStale())
        assertFalse(cache.exists())
        assertEquals(4, repo(cache, { null }).load().size)
    }

    @Test
    fun freshFetchIsCachedOrderedAndUsedNextTime() {
        val cache = File(tmp.root, "cache.json")
        var calls = 0
        val remote = """[{"nanoid":"n1","name":"New One","sources":{"streams":["https://x/n.m3u8"]}},
            {"nanoid":"c5","name":"Channel 5","sources":{"streams":["https://x/5.m3u8"]}}]"""
        val r = repo(cache, { calls++; remote })
        val fresh = r.refreshIfStale()!!
        assertEquals(listOf("Channel 5", "New One"), fresh.map { it.name })
        assertTrue(cache.exists())
        assertFalse(r.isStale())
        assertEquals(listOf("Channel 5", "New One"), r.load().map { it.name })
        assertNull(r.refreshIfStale())
        assertEquals(1, calls)
    }

    @Test
    fun staleCacheIsRefreshed() {
        val cache = File(tmp.root, "cache.json")
        var now = 1_000_000_000_000L
        cache.writeText("""[{"nanoid":"o","name":"Old","sources":{"streams":["https://x/o.m3u8"]}}]""")
        cache.setLastModified(now)
        val r = repo(cache, { """[{"nanoid":"n","name":"New","sources":{"streams":["https://x/n.m3u8"]}}]""" }, { now })
        assertFalse(r.isStale())
        now += ThaiChannelRepository.TTL_MS + 1
        assertTrue(r.isStale())
        assertEquals(listOf("New"), r.refreshIfStale()!!.map { it.name })
        assertEquals(listOf("New"), r.load().map { it.name })
    }

    @Test
    fun corruptCacheFallsBackToBundled() {
        val cache = File(tmp.root, "cache.json")
        cache.writeText("not json")
        assertEquals(4, repo(cache, { null }).load().size)
    }
}
