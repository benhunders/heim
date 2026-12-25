package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Dock persistence, modelled the way LauncherViewModel does it: [saved] stands in for the
 * "favorites" preference, and reload() is what a fresh start reads back.
 */
class DockOrderTest {
    private val tvapp = "no.tvapp.atv"
    private val youtube = "com.google.android.youtube.tv"
    private val netflix = "com.netflix.ninja"
    private val plex = "com.plexapp.android"
    private val picker = "url:picker"
    private val streamA = "url:stream-a"
    private val streamB = "url:stream-b"
    private val shortcuts = listOf(picker, streamA, streamB)

    private var saved: List<String>? = null

    private fun reload(): List<String> =
        saved?.let { DockOrder.withShortcuts(it, shortcuts) } ?: DockOrder.defaults(listOf(tvapp, youtube), shortcuts)

    private fun addFavorite(pkg: String) {
        saved = reload() - pkg + pkg
    }

    private fun removeFavorite(pkg: String) {
        saved = reload() - pkg
    }

    /** Moves [id] by [delta] places in the shown dock and saves, as moveBy + endMove do. */
    private fun move(id: String, delta: Int) {
        val dock = reload().toMutableList()
        val from = dock.indexOf(id)
        val to = (from + delta).coerceIn(0, dock.lastIndex)
        dock.add(to, dock.removeAt(from))
        val previous = saved.orEmpty()
        saved = dock + previous.filter { it !in dock }
    }

    @Test
    fun firstBootKeepsDefaultDockOrder() {
        assertEquals(listOf(tvapp, youtube, picker, streamA, streamB), reload())
    }

    @Test
    fun dockSavedBeforeShortcutsWereListedKeepsItsOrder() {
        saved = listOf(tvapp, youtube, netflix)
        assertEquals(listOf(tvapp, youtube, netflix, picker, streamA, streamB), reload())
    }

    @Test
    fun addedFavoritePersistsOnReload() {
        saved = listOf(tvapp, youtube)
        addFavorite(netflix)
        assertEquals(listOf(tvapp, youtube, picker, streamA, streamB, netflix), reload())
        assertEquals(reload(), reload())
    }

    @Test
    fun removedFavoriteStaysRemovedOnReload() {
        saved = listOf(tvapp, youtube, netflix)
        removeFavorite(youtube)
        assertEquals(listOf(tvapp, netflix, picker, streamA, streamB), reload())
    }

    @Test
    fun reorderedFavoritesKeepExactOrderOnReload() {
        saved = listOf(tvapp, youtube, netflix, plex)
        move(plex, -3)
        move(youtube, 1)
        assertEquals(listOf(plex, tvapp, netflix, youtube, picker, streamA, streamB), reload())
    }

    @Test
    fun thaiTvTileMovesBeforeAppsAndStaysThereOnReload() {
        saved = listOf(tvapp, youtube)
        move(picker, -2)
        assertEquals(listOf(picker, tvapp, youtube, streamA, streamB), reload())
    }

    @Test
    fun streamTileMovesBetweenAppsAndStaysThereOnReload() {
        saved = listOf(tvapp, youtube, netflix)
        move(streamA, -2)
        assertEquals(listOf(tvapp, youtube, streamA, netflix, picker, streamB), reload())
    }

    @Test
    fun lastShortcutTileMovesToFrontAndStaysThereOnReload() {
        saved = listOf(tvapp, youtube)
        move(streamB, -4)
        assertEquals(listOf(streamB, tvapp, youtube, picker, streamA), reload())
    }

    @Test
    fun shortcutTilesReorderAmongEachOtherAndPersist() {
        saved = listOf(tvapp, youtube)
        move(streamB, -2)
        move(streamA, 1)
        assertEquals(listOf(tvapp, youtube, streamB, picker, streamA), reload())
        addFavorite(netflix)
        assertEquals(listOf(tvapp, youtube, streamB, picker, streamA, netflix), reload())
    }
}
