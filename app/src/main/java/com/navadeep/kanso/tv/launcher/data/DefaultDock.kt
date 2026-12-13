package com.navadeep.kanso.tv.launcher.data

/**
 * The default dock apps, in order. URL shortcuts (Thai TV 5) are added after them, so the default
 * dock is RiksTV, YouTube, Thai TV 5. Other apps stay reachable in All Apps.
 */
object DefaultDock {
    val packages = listOf(
        "no.rikstv.atv",
        "com.google.android.youtube.tv",
    )

    /** The defaults that are installed. */
    fun defaults(installed: Set<String>): List<String> = packages.filter { it in installed }
}
