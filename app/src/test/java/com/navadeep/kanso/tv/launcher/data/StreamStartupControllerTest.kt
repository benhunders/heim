package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamStartupControllerTest {
    private fun controller(vararg urls: String) =
        StreamStartupController(StreamFallback(urls.toList())).also { it.reset() }

    @Test
    fun watchdogFiresBeforeReadyAdvancesToNextUrl() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        assertTrue(first.armWatchdog)
        assertTrue(c.onWatchdog(first.token))
        assertEquals("https://b", c.currentUrl)
    }

    @Test
    fun readyCancelsWatchdogSoLateWatchdogDoesNotAdvance() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        assertTrue(c.onReady(first.token))
        assertFalse(c.onWatchdog(first.token))
        assertEquals("https://a", c.currentUrl)
    }

    @Test
    fun errorCancelsWatchdogAndAdvancesOnce() {
        val c = controller("https://a", "https://b", "https://c")
        val first = c.beginAttempt()
        assertEquals(true, c.onError(first.token))
        assertEquals("https://b", c.currentUrl)
        // The watchdog and a second error for the failed attempt are ignored.
        assertFalse(c.onWatchdog(first.token))
        assertNull(c.onError(first.token))
        assertEquals("https://b", c.currentUrl)
    }

    @Test
    fun watchdogThenErrorForSameAttemptAdvancesOnlyOnce() {
        val c = controller("https://a", "https://b", "https://c")
        val first = c.beginAttempt()
        assertTrue(c.onWatchdog(first.token))
        assertNull(c.onError(first.token))
        assertEquals("https://b", c.currentUrl)
    }

    @Test
    fun lastUrlDoesNotArmWatchdogAndItsWatchdogNeverAdvances() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        assertTrue(c.onWatchdog(first.token))
        val last = c.beginAttempt()
        assertFalse(last.armWatchdog)
        assertFalse(c.onWatchdog(last.token))
        assertEquals("https://b", c.currentUrl)
        assertEquals(false, c.onError(last.token))
        assertNull(c.currentUrl)
    }

    @Test
    fun singleUrlNeverArmsWatchdog() {
        val c = controller("https://stream-a")
        val only = c.beginAttempt()
        assertFalse(only.armWatchdog)
        assertFalse(c.onWatchdog(only.token))
        assertEquals("https://stream-a", c.currentUrl)
    }

    @Test
    fun cancelDisarmsSoWatchdogAndErrorAreIgnored() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        c.cancel()
        assertFalse(c.onWatchdog(first.token))
        assertNull(c.onError(first.token))
        assertFalse(c.onReady(first.token))
        assertEquals("https://a", c.currentUrl)
    }

    @Test
    fun staleAttemptCallbackIsIgnoredAfterNextAttemptStarts() {
        val c = controller("https://a", "https://b", "https://c")
        val first = c.beginAttempt()
        assertTrue(c.onWatchdog(first.token))
        val second = c.beginAttempt()
        assertTrue(second.token != first.token)
        // Late callbacks from the first attempt don't touch the second.
        assertFalse(c.onWatchdog(first.token))
        assertNull(c.onError(first.token))
        assertFalse(c.onReady(first.token))
        assertEquals("https://b", c.currentUrl)
        // The second attempt still works normally.
        assertTrue(c.onWatchdog(second.token))
        assertEquals("https://c", c.currentUrl)
    }

    @Test
    fun restartingSameUrlIgnoresPreviousAttempt() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        c.cancel() // onStop
        val again = c.beginAttempt() // onStart
        assertFalse(c.onWatchdog(first.token))
        assertTrue(c.onWatchdog(again.token))
        assertEquals("https://b", c.currentUrl)
    }

    @Test
    fun resetGoesBackToFirstUrlAndDropsActiveAttempt() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        assertTrue(c.onWatchdog(first.token))
        c.reset()
        assertEquals("https://a", c.currentUrl)
        assertFalse(c.onWatchdog(first.token))
        assertTrue(c.beginAttempt().armWatchdog)
    }

    @Test
    fun errorAfterReadyStillAdvancesToNextUrl() {
        val c = controller("https://a", "https://b")
        val first = c.beginAttempt()
        assertTrue(c.onReady(first.token))
        assertEquals(true, c.onError(first.token))
        assertEquals("https://b", c.currentUrl)
    }
}
