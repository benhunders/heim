package com.navadeep.kanso.tv.launcher.data

private const val TAILSCALE = "com.tailscale.ipn"

/** Returns null once defaults have been applied so users can unhide any app. */
fun hiddenPackagesToSave(hidden: Set<String>, hasFavorites: Boolean, tailscaleMigrated: Boolean): Set<String>? {
    if (tailscaleMigrated) return null
    if (hidden.isNotEmpty() || hasFavorites) return hidden + TAILSCALE
    return setOf(
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.android.tv.settings",
        "com.google.android.katniss",
        TAILSCALE,
    )
}
