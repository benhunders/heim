package com.navadeep.kanso.tv.launcher.ui

/** Where focus is on the home screen. */
enum class HomeArea { Home, Dock, AllApps }

fun homeArea(homeView: Boolean, inGrid: Boolean): HomeArea = when {
    inGrid -> HomeArea.AllApps
    homeView -> HomeArea.Home
    else -> HomeArea.Dock
}

/** The wallpaper stays on the home view and the dock; it fades away only in All Apps. */
fun wallpaperVisible(area: HomeArea): Boolean = area != HomeArea.AllApps

/**
 * Extra black over the wallpaper while focus is on the dock, so the tiles, their labels and the
 * clock stay easy to read over a bright photo.
 */
fun wallpaperDim(area: HomeArea): Float = if (area == HomeArea.Dock) DOCK_WALLPAPER_DIM else 0f

const val DOCK_WALLPAPER_DIM = 0.35f
