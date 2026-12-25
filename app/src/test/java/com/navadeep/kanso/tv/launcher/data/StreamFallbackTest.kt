package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamFallbackTest {
    @Test
    fun advancesThroughUrlsThenStops() {
        val f = StreamFallback(listOf("https://a", "https://b", "https://c"))
        assertEquals("https://a", f.current())
        assertTrue(f.onError())
        assertEquals("https://b", f.current())
        assertTrue(f.onError())
        assertEquals("https://c", f.current())
        assertFalse(f.onError())
        assertNull(f.current())
        assertFalse(f.onError())
        assertNull(f.current())
    }

    @Test
    fun singleUrlFailsStraightToError() {
        val f = StreamFallback(listOf("https://stream-a"))
        assertEquals("https://stream-a", f.current())
        assertFalse(f.onError())
        assertNull(f.current())
    }

    @Test
    fun retryStartsAgainFromTheFirstUrl() {
        val f = StreamFallback(listOf("https://a", "https://b"))
        f.onError()
        f.onError()
        f.reset()
        assertEquals("https://a", f.current())
    }

    @Test
    fun blankAndDuplicateUrlsAreSkipped() {
        val f = StreamFallback(listOf("", " https://a ", "https://a"))
        assertEquals("https://a", f.current())
        assertFalse(f.onError())
        assertNull(StreamFallback(emptyList()).current())
    }

    @Test
    fun urlListPrefersTheListAndFallsBackToTheSingleUrl() {
        assertEquals(listOf("https://a", "https://b"), StreamFallback.urlsFor(listOf("https://a", "https://b"), "https://a"))
        assertEquals(listOf("https://stream-a"), StreamFallback.urlsFor(null, "https://stream-a"))
        assertEquals(listOf("https://stream-a"), StreamFallback.urlsFor(emptyList(), "https://stream-a"))
        assertEquals(emptyList<String>(), StreamFallback.urlsFor(null, null))
    }
}
