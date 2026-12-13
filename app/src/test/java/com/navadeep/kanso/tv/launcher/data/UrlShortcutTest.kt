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
        assertTrue(UrlShortcut.isShortcut("url:tv5"))
        assertFalse(UrlShortcut.isShortcut("com.google.android.youtube.tv"))
        val tv5 = UrlShortcuts.find("url:tv5")!!
        assertEquals("Thai TV 5", tv5.label)
        assertEquals(ShortcutKind.Stream, tv5.kind)
        assertEquals("https://nodelive.thaitv5hd.com/hls/tv5hdlive-for-thaitv5hdcom/master.m3u8", tv5.streamUrl)
    }

    @Test
    fun defaultDockIsRikstvThenYoutubeWhenInstalled() {
        val installed = setOf("com.netflix.ninja", "com.google.android.youtube.tv", "no.rikstv.atv", "com.google.android.youtube.tvmusic")
        assertEquals(listOf("no.rikstv.atv", "com.google.android.youtube.tv"), DefaultDock.defaults(installed))
        assertEquals(listOf("com.google.android.youtube.tv"), DefaultDock.defaults(installed - "no.rikstv.atv"))
    }
}
