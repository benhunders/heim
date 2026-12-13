package com.navadeep.kanso.tv.launcher.data

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/**
 * Full-screen native player for a stream shortcut (HLS). Autoplay, no controls; Back exits to home.
 * On a playback error it shows a message with Retry and, if a fallback page is set, "Open website".
 */
@OptIn(UnstableApi::class)
class StreamPlayerActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var errorPanel: View
    private lateinit var retryButton: Button
    private var failed = false

    private val streamUrl by lazy { intent.getStringExtra(EXTRA_STREAM_URL).orEmpty() }
    private val fallbackUrl by lazy { intent.getStringExtra(EXTRA_FALLBACK_URL) }
    private val title by lazy { intent.getStringExtra(EXTRA_TITLE).orEmpty() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (streamUrl.isEmpty()) {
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
        if (streamUrl.isNotEmpty() && !failed) startPlayback()
    }

    override fun onStop() {
        releasePlayer()
        super.onStop()
    }

    private fun startPlayback() {
        releasePlayer()
        errorPanel.visibility = View.GONE
        val exo = ExoPlayer.Builder(this).build()
        player = exo
        playerView.player = exo
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = showError()
        })
        exo.setMediaItem(MediaItem.fromUri(streamUrl))
        exo.playWhenReady = true
        exo.prepare()
    }

    private fun releasePlayer() {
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

    companion object {
        const val EXTRA_STREAM_URL = "stream_url"
        const val EXTRA_FALLBACK_URL = "fallback_url"
        const val EXTRA_TITLE = "title"
        private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
