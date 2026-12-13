package com.navadeep.kanso.tv.launcher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri

/**
 * A tile that opens a web address instead of an installed app. [id] stands in for a package name
 * in the dock, so it starts with [ID_PREFIX] and can never clash with a real package.
 */
data class UrlShortcut(
    val id: String,
    val label: String,
    /** Short text drawn on the tile, e.g. "TV5". */
    val tileText: String,
    val url: String,
    /** Tried first, when set; otherwise any app that handles the link. */
    val preferredPackage: String? = null,
    val accent: Color = Color(0xFF2E7D32),
) {
    companion object {
        const val ID_PREFIX = "url:"

        fun isShortcut(id: String) = id.startsWith(ID_PREFIX)
    }
}

/** The URL shortcuts shown after the favorite apps in the dock. */
object UrlShortcuts {
    val all = listOf(
        // Thai TV5 (Royal Thai Army TV). The live page plays a direct HLS stream in its own player.
        UrlShortcut(
            id = "url:tv5",
            label = "TV5",
            tileText = "TV5",
            url = "https://thaitv5hd.com/live/",
        ),
    )

    fun find(id: String): UrlShortcut? = all.find { it.id == id }

    /** A stand-in [LauncherApp] so the shortcut can use the normal tiles, focus and backdrop. */
    fun asLauncherApp(context: Context, shortcut: UrlShortcut): LauncherApp = LauncherApp(
        packageName = shortcut.id,
        component = android.content.ComponentName(context.packageName, shortcut.id),
        label = shortcut.label,
        isLeanback = true,
        isSystemApp = true,
        isUpdatedSystemApp = false,
        category = AppCategory.Other,
        banner = null,
        icon = textIcon(shortcut.tileText).asImageBitmap(),
        accent = shortcut.accent,
        lastUpdateTime = 0L,
        installTime = 0L,
    )

    private fun textIcon(text: String): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 46f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        Canvas(bitmap).drawText(text, size / 2f, y, paint)
        return bitmap
    }
}

/** Where a URL shortcut opens, in the order to try. */
enum class UrlTarget { PreferredApp, AnyApp, WebView }

/** Preferred app first if one is set, then any app that handles the link, then the browser page in a WebView. */
fun urlTargets(preferredPackage: String?): List<UrlTarget> = buildList {
    if (!preferredPackage.isNullOrBlank()) add(UrlTarget.PreferredApp)
    add(UrlTarget.AnyApp)
    add(UrlTarget.WebView)
}

/** Opens [shortcut], trying each target until one starts. */
fun openUrlShortcut(context: Context, shortcut: UrlShortcut) {
    for (target in urlTargets(shortcut.preferredPackage)) {
        val intent = when (target) {
            UrlTarget.PreferredApp -> viewIntent(shortcut.url).setPackage(shortcut.preferredPackage)
            UrlTarget.AnyApp -> viewIntent(shortcut.url)
            UrlTarget.WebView -> Intent(context, UrlWebViewActivity::class.java)
                .putExtra(UrlWebViewActivity.EXTRA_URL, shortcut.url)
                .putExtra(UrlWebViewActivity.EXTRA_TITLE, shortcut.label)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Try the next target.
        } catch (_: SecurityException) {
            // Not allowed to open that app; try the next target.
        }
    }
}

private fun viewIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
