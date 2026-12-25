package com.navadeep.kanso.tv.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperVisibilityTest {
    @Test
    fun focusMapsToHomeDockOrAllApps() {
        assertEquals(HomeArea.Home, homeArea(homeView = true, inGrid = false))
        assertEquals(HomeArea.Dock, homeArea(homeView = false, inGrid = false))
        assertEquals(HomeArea.AllApps, homeArea(homeView = false, inGrid = true))
        // All Apps wins even if the home view flag hasn't been cleared yet.
        assertEquals(HomeArea.AllApps, homeArea(homeView = true, inGrid = true))
    }

    @Test
    fun wallpaperStaysOnHomeAndDockAndLeavesInAllApps() {
        assertTrue(wallpaperVisible(HomeArea.Home))
        assertTrue(wallpaperVisible(HomeArea.Dock))
        assertFalse(wallpaperVisible(HomeArea.AllApps))
    }

    @Test
    fun wallpaperIsDimmedOnlyOnTheDock() {
        assertEquals(0f, wallpaperDim(HomeArea.Home), 0f)
        assertEquals(DOCK_WALLPAPER_DIM, wallpaperDim(HomeArea.Dock), 0f)
        assertEquals(0f, wallpaperDim(HomeArea.AllApps), 0f)
        assertTrue(DOCK_WALLPAPER_DIM > 0f && DOCK_WALLPAPER_DIM < 1f)
    }
}
