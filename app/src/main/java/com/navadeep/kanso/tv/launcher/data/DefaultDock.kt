package com.navadeep.kanso.tv.launcher.data

/**
 * The default dock apps, in order. URL shortcuts from [UrlShortcuts] are added after them.
 * Other apps stay reachable in All Apps.
 */
object DefaultDock {
    val packages = listOf(
        "com.google.android.youtube.tv",
    )

    /** The defaults that are installed. */
    fun defaults(installed: Set<String>): List<String> = packages.filter { it in installed }
}
