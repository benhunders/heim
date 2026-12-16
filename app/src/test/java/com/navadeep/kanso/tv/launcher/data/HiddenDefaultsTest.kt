package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HiddenDefaultsTest {
    private val tailscale = "com.tailscale.ipn"

    @Test
    fun freshInstallHidesTailscaleAlongsideSystemApps() {
        assertEquals(
            setOf(
                "com.google.android.tvlauncher",
                "com.google.android.apps.tv.launcherx",
                "com.android.tv.settings",
                "com.google.android.katniss",
                tailscale,
            ),
            hiddenPackagesToSave(emptySet(), hasFavorites = false, tailscaleMigrated = false),
        )
    }

    @Test
    fun existingInstallAddsOnlyTailscaleAndPreservesHiddenApps() {
        val hidden = setOf("com.example.hidden")
        assertEquals(hidden + tailscale, hiddenPackagesToSave(hidden, hasFavorites = true, tailscaleMigrated = false))
    }

    @Test
    fun existingInstallWithAllAppsVisibleKeepsSystemAppsVisible() {
        assertEquals(setOf(tailscale), hiddenPackagesToSave(emptySet(), hasFavorites = true, tailscaleMigrated = false))
    }

    @Test
    fun alreadyHiddenTailscaleStillCompletesMigrationThenSkipsSecondRun() {
        val hidden = setOf(tailscale)
        assertEquals(hidden, hiddenPackagesToSave(hidden, hasFavorites = false, tailscaleMigrated = false))
        assertNull(hiddenPackagesToSave(hidden, hasFavorites = false, tailscaleMigrated = true))
    }

    @Test
    fun unhidingTailscaleAfterMigrationSticksEvenWithNoOtherPreferences() {
        assertNull(hiddenPackagesToSave(emptySet(), hasFavorites = false, tailscaleMigrated = true))
    }
}
