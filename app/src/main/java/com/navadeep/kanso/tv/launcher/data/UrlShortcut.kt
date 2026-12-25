package com.navadeep.kanso.tv.launcher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri

/** What a shortcut tile opens. */
enum class ShortcutKind {
    /** A web address, opened in an app that handles links, or in the WebView. */
    Link,
    /** A direct stream (HLS), played in the native full-screen player. */
    Stream,
    /** Opens the Thai TV channel picker. */
    ChannelPicker,
}

/**
 * A tile that opens a web address or a stream instead of an installed app. [id] stands in for a
 * package name in the dock, so it starts with [ID_PREFIX] and can never clash with a real package.
 */
data class UrlShortcut(
    val id: String,
    val label: String,
    /** Short text drawn on the tile, e.g. "NEWS". */
    val tileText: String,
    /** The web page: opened directly for [ShortcutKind.Link], the fallback for [ShortcutKind.Stream]. */
    val url: String,
    val kind: ShortcutKind = ShortcutKind.Link,
    /** For [ShortcutKind.Stream]: the direct stream URL (HLS). */
    val streamUrl: String? = null,
    /** Tried first, when set; otherwise any app that handles the link. */
    val preferredPackage: String? = null,
    val accent: Color = Color(0xFF2E7D32),
    /** Optional 16:9 tile artwork, shown like an app's TV banner. */
    @param:androidx.annotation.DrawableRes val banner: Int? = null,
) {
    companion object {
        const val ID_PREFIX = "url:"

        fun isShortcut(id: String) = id.startsWith(ID_PREFIX)
    }
}

/**
 * The URL shortcuts shown after the favorite apps in the dock. Empty by default; add entries here
 * to ship link, stream or channel-picker tiles. See sample-config/README.md for examples.
 */
object UrlShortcuts {
    val all = emptyList<UrlShortcut>()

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
        banner = shortcut.banner?.let { res ->
            android.graphics.BitmapFactory.decodeResource(context.resources, res)?.asImageBitmap()
        },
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
enum class UrlTarget { Player, PreferredApp, AnyApp, WebView }

/**
 * A stream shortcut opens the native player first. A link shortcut tries the preferred app if one
 * is set, then any app that handles the link. Either ends with the WebView.
 */
fun urlTargets(kind: ShortcutKind, preferredPackage: String?): List<UrlTarget> = buildList {
    if (kind == ShortcutKind.Stream) {
        add(UrlTarget.Player)
    } else {
        if (!preferredPackage.isNullOrBlank()) add(UrlTarget.PreferredApp)
        add(UrlTarget.AnyApp)
    }
    add(UrlTarget.WebView)
}

/**
 * Google TV without a browser resolves web links to a stub activity
 * (com.android.tv.frameworkpackagestubs/.Stubs$BrowserStub) that does nothing. Such stubs don't
 * count as a handler, so the WebView fallback still gets a chance.
 */
fun isStubHandler(packageName: String?, className: String?): Boolean {
    if (packageName == STUB_PACKAGE) return true
    val simpleName = className?.substringAfterLast('.')?.substringAfterLast('$') ?: return false
    return simpleName.endsWith("Stub")
}

private const val STUB_PACKAGE = "com.android.tv.frameworkpackagestubs"

/** Opens [shortcut]. Returns whether something was started. */
fun openUrlShortcut(context: Context, shortcut: UrlShortcut): Boolean {
    if (shortcut.kind == ShortcutKind.ChannelPicker) {
        return try {
            context.startActivity(
                Intent(context, ThaiChannelPickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
    for (target in urlTargets(shortcut.kind, shortcut.preferredPackage)) {
        val intent = when (target) {
            UrlTarget.Player -> Intent(context, StreamPlayerActivity::class.java)
                .putExtra(StreamPlayerActivity.EXTRA_STREAM_URL, shortcut.streamUrl ?: shortcut.url)
                .putExtra(StreamPlayerActivity.EXTRA_FALLBACK_URL, shortcut.url)
                .putExtra(StreamPlayerActivity.EXTRA_TITLE, shortcut.label)
            UrlTarget.PreferredApp -> viewIntent(shortcut.url).setPackage(shortcut.preferredPackage)
            UrlTarget.AnyApp -> viewIntent(shortcut.url)
            UrlTarget.WebView -> webViewIntent(context, shortcut.url, shortcut.label)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (target == UrlTarget.PreferredApp || target == UrlTarget.AnyApp) {
            if (!hasRealHandler(context, intent)) continue
        }
        try {
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try the next target.
        } catch (_: SecurityException) {
            // Not allowed to open that app; try the next target.
        }
    }
    return false
}

internal fun webViewIntent(context: Context, url: String, title: String): Intent =
    Intent(context, UrlWebViewActivity::class.java)
        .putExtra(UrlWebViewActivity.EXTRA_URL, url)
        .putExtra(UrlWebViewActivity.EXTRA_TITLE, title)

/** Whether an installed, non-stub activity handles [intent]. */
private fun hasRealHandler(context: Context, intent: Intent): Boolean =
    context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).any {
        val info = it.activityInfo
        info != null && info.exported && !isStubHandler(info.packageName, info.name)
    }

private fun viewIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
