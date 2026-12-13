package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlShortcutTest {
    @Test
    fun preferredAppComesFirstWhenSet() {
        assertEquals(
            listOf(UrlTarget.PreferredApp, UrlTarget.AnyApp, UrlTarget.WebView),
            urlTargets("com.google.android.youtube.tv"),
        )
    }

    @Test
    fun withoutPreferredAppAnyAppThenWebView() {
        assertEquals(listOf(UrlTarget.AnyApp, UrlTarget.WebView), urlTargets(null))
        assertEquals(listOf(UrlTarget.AnyApp, UrlTarget.WebView), urlTargets(""))
    }

    @Test
    fun shortcutIdsAreRecognised() {
        assertTrue(UrlShortcut.isShortcut("url:tv5"))
        assertFalse(UrlShortcut.isShortcut("com.google.android.youtube.tv"))
        assertEquals("https://thaitv5hd.com/live/", UrlShortcuts.find("url:tv5")?.url)
    }
}
