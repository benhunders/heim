package com.navadeep.kanso.tv.launcher.data

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.PlayerView

/**
 * Full-screen native player for a stream shortcut (HLS). Autoplay, no controls; Back exits to home.
 * On a playback error it tries the next stream URL of the channel, if any, and only then shows a
 * message with Retry and, if a fallback page is set, "Open website". While another URL is left, a
 * startup watchdog also moves on if the current URL isn't ready within [STARTUP_WATCHDOG_MS], so a
 * slow or stalled stream doesn't hang. HTTP connect and read timeouts are [HTTP_TIMEOUT_MS].
 */
@OptIn(UnstableApi::class)
class StreamPlayerActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var errorPanel: View
    private lateinit var retryButton: Button
    private var failed = false
    private var started = false
    private val startup by lazy { StreamStartupController(fallback) }
    private val handler = Handler(Looper.getMainLooper())
    private var watchdog: Runnable? = null

    // Lazy: the intent is not attached yet while the activity is being constructed.
    private val fallback by lazy { StreamFallback(
        StreamFallback.urlsFor(intent.getStringArrayListExtra(EXTRA_STREAM_URLS), intent.getStringExtra(EXTRA_STREAM_URL)),
    ) }
    private val fallbackUrl by lazy { intent.getStringExtra(EXTRA_FALLBACK_URL) }
    private val title by lazy { intent.getStringExtra(EXTRA_TITLE).orEmpty() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (fallback.current() == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        playerView = PlayerView(this).apply {
            useController = false
            setBackgroundColor(Color.BLACK)
        }
        errorPanel = buildErrorPanel()
        setContentView(
            FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                addView(playerView, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(errorPanel, FrameLayout.LayoutParams(MATCH, MATCH))
            },
        )
    }

    override fun onStart() {
        super.onStart()
        started = true
        if (fallback.current() != null && !failed) startPlayback()
    }

    override fun onStop() {
        started = false
        startup.cancel()
        releasePlayer()
        super.onStop()
    }

    private fun startPlayback() {
        releasePlayer()
        errorPanel.visibility = View.GONE
        val url = startup.currentUrl ?: return
        val attempt = startup.beginAttempt()
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(httpDataSourceFactory())
                    .setLoadErrorHandlingPolicy(loadErrorPolicy(hasFallback = attempt.armWatchdog)),
            )
            .build()
        player = exo
        playerView.player = exo
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && startup.onReady(attempt.token)) cancelWatchdog()
            }

            override fun onPlayerError(error: PlaybackException) {
                val hasNext = startup.onError(attempt.token) ?: return
                cancelWatchdog()
                if (hasNext) {
                    // Try the next stream URL after this callback returns.
                    playerView.post { if (started && startup.currentUrl != null) startPlayback() }
                } else {
                    showError()
                }
            }
        })
        if (attempt.armWatchdog) armWatchdog(attempt.token)
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.playWhenReady = true
        exo.prepare()
    }

    private fun armWatchdog(token: Int) {
        cancelWatchdog()
        val runnable = Runnable {
            watchdog = null
            if (started && startup.onWatchdog(token)) startPlayback()
        }
        watchdog = runnable
        handler.postDelayed(runnable, STARTUP_WATCHDOG_MS)
    }

    private fun cancelWatchdog() {
        watchdog?.let(handler::removeCallbacks)
        watchdog = null
    }

    private fun httpDataSourceFactory(): DefaultDataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(HTTP_TIMEOUT_MS)
            .setReadTimeoutMs(HTTP_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
        return DefaultDataSource.Factory(this, http)
    }

    /** While another URL is left, fail fast (1 retry) so the next URL gets its turn; otherwise retry normally. */
    private fun loadErrorPolicy(hasFallback: Boolean) =
        DefaultLoadErrorHandlingPolicy(if (hasFallback) RETRIES_WITH_FALLBACK else RETRIES_LAST_URL)

    private fun releasePlayer() {
        cancelWatchdog()
        startup.cancel()
        playerView.player = null
        player?.release()
        player = null
    }

    private fun showError() {
        failed = true
        releasePlayer()
        errorPanel.visibility = View.VISIBLE
        retryButton.requestFocus()
    }

    private fun buildErrorPanel(): View {
        val retry = Button(this).apply {
            text = "Retry"
            textSize = 22f
            setOnClickListener {
                failed = false
                startup.reset()
                startPlayback()
            }
        }
        retryButton = retry
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(retry)
            if (!fallbackUrl.isNullOrEmpty()) {
                addView(
                    Button(this@StreamPlayerActivity).apply {
                        text = "Open website"
                        textSize = 22f
                        setOnClickListener {
                            startActivity(webViewIntent(this@StreamPlayerActivity, fallbackUrl!!, title))
                            finish()
                        }
                    },
                    LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = 32 },
                )
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            addView(
                TextView(this@StreamPlayerActivity).apply {
                    text = if (title.isEmpty()) "This stream is not available right now" else "$title is not available right now"
                    setTextColor(Color.WHITE)
                    textSize = 32f
                    gravity = Gravity.CENTER
                },
                LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = 40 },
            )
            addView(row)
        }
    }

    override fun onDestroy() {
        cancelWatchdog()
        startup.cancel()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val HTTP_TIMEOUT_MS = 5_000
        const val STARTUP_WATCHDOG_MS = 7_000L
        private const val RETRIES_WITH_FALLBACK = 1
        private const val RETRIES_LAST_URL = DefaultLoadErrorHandlingPolicy.DEFAULT_MIN_LOADABLE_RETRY_COUNT
        const val EXTRA_STREAM_URL = "stream_url"
        /** Optional ordered list of stream URLs; the player falls back through them on errors. */
        const val EXTRA_STREAM_URLS = "stream_urls"
        const val EXTRA_FALLBACK_URL = "fallback_url"
        const val EXTRA_TITLE = "title"
        private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
