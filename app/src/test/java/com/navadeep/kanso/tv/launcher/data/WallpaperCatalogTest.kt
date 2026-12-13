package com.navadeep.kanso.tv.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WallpaperCatalogTest {
    // Gradle runs unit tests from the module directory.
    private val assets = File("src/main/assets")
    private val attribution = File("../ATTRIBUTION.md")

    @Test
    fun natureWallpapersAreBundledAndCredited() {
        val license = Regex(""" · Wikimedia Commons \((CC BY|CC BY-SA) \d\.\d\)$""")
        for (wallpaper in WallpaperCatalog.Nature) {
            assertTrue(wallpaper.key, wallpaper.title.isNotBlank())
            assertTrue(wallpaper.key, wallpaper.credit.substringBefore(" · ").isNotBlank())
            assertTrue(wallpaper.credit, license.containsMatchIn(wallpaper.credit))
            assertEquals(null, wallpaper.url)
            val asset = File(assets, wallpaper.asset!!)
            assertTrue("missing $asset", asset.isFile && asset.length() > 0)
        }
    }

    @Test
    fun everyBundledImageIsInTheCatalogAndAttributed() {
        val listed = WallpaperCatalog.Nature.map { it.asset!!.substringAfterLast('/') }.toSet()
        val bundled = File(assets, "wallpapers").list().orEmpty().toSet()
        assertEquals(listed, bundled)
        val credits = attribution.readText()
        for (wallpaper in WallpaperCatalog.Nature) {
            assertTrue("${wallpaper.key} not in ATTRIBUTION.md", "`${wallpaper.asset}`" in credits)
        }
    }

    @Test
    fun keysAreUniqueAndNatureMixesNorwayAndThailand() {
        val all = WallpaperCatalog.Nature + WallpaperCatalog.Art + WallpaperCatalog.Earth
        assertEquals(all.size, all.map { it.key }.toSet().size)
        val norway = WallpaperCatalog.Nature.count { it.key.startsWith("nature-no-") }
        val thailand = WallpaperCatalog.Nature.count { it.key.startsWith("nature-th-") }
        assertEquals(WallpaperCatalog.Nature.size, norway + thailand)
        assertEquals(norway, thailand)
    }
}
