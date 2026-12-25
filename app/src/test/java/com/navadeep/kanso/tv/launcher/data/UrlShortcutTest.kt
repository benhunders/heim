package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlShortcutTest {
    @Test
    fun linkWithPreferredAppTriesItFirst() {
        assertEquals(
            listOf(UrlTarget.PreferredApp, UrlTarget.AnyApp, UrlTarget.WebView),
            urlTargets(ShortcutKind.Link, "com.google.android.youtube.tv"),
        )
    }

    @Test
    fun linkWithoutPreferredAppTriesAnyAppThenWebView() {
        assertEquals(listOf(UrlTarget.AnyApp, UrlTarget.WebView), urlTargets(ShortcutKind.Link, null))
        assertEquals(listOf(UrlTarget.AnyApp, UrlTarget.WebView), urlTargets(ShortcutKind.Link, ""))
    }

    @Test
    fun streamOpensNativePlayerThenWebView() {
        assertEquals(listOf(UrlTarget.Player, UrlTarget.WebView), urlTargets(ShortcutKind.Stream, null))
    }

    @Test
    fun googleTvBrowserStubIsNotAHandler() {
        assertTrue(isStubHandler("com.android.tv.frameworkpackagestubs", "com.android.tv.frameworkpackagestubs.Stubs\$BrowserStub"))
        assertTrue(isStubHandler("com.example", "com.example.BrowserStub"))
        assertTrue(isStubHandler("com.example", "com.example.stubs.Stub"))
        assertFalse(isStubHandler("com.android.chrome", "com.google.android.apps.chrome.Main"))
        assertFalse(isStubHandler("com.example", "com.example.Stubborn"))
        assertFalse(isStubHandler(null, null))
    }

    @Test
    fun shortcutIdsAreRecognised() {
        assertTrue(UrlShortcut.isShortcut("url:example"))
        assertFalse(UrlShortcut.isShortcut("com.google.android.youtube.tv"))
    }

    @Test
    fun noUrlShortcutsAreShippedByDefault() {
        assertEquals(emptyList<String>(), UrlShortcuts.all.map { it.id })
        assertEquals(null, UrlShortcuts.find("url:example"))
    }

    @Test
    fun defaultDockIsYoutubeWhenInstalled() {
        val installed = setOf("com.netflix.ninja", "com.google.android.youtube.tv", "com.google.android.youtube.tvmusic")
        assertEquals(listOf("com.google.android.youtube.tv"), DefaultDock.defaults(installed))
        assertEquals(emptyList<String>(), DefaultDock.defaults(installed - "com.google.android.youtube.tv"))
    }
}
