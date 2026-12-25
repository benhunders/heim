package com.navadeep.kanso.tv.launcher.data

/**
 * The dock order saved in preferences: favorite apps and URL shortcut tiles (url:*) in one list.
 * Shortcuts saved before they were part of the list are missing from it; they go at the end,
 * which is where they were always shown.
 */
object DockOrder {

    fun withShortcuts(saved: List<String>, shortcutIds: List<String>): List<String> =
        saved + shortcutIds.filter { it !in saved }

    /** First run: the installed default apps, then the shortcut tiles. */
    fun defaults(defaultApps: List<String>, shortcutIds: List<String>): List<String> =
        defaultApps + shortcutIds
}
