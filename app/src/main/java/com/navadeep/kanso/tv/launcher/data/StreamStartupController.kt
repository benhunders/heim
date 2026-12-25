package com.navadeep.kanso.tv.launcher.data

/**
 * Decides when the player moves on to a channel's next stream URL: on a playback error, or when a
 * startup stall watchdog fires because the current URL hasn't become ready in time.
 *
 * Every URL load is an attempt with its own token. Callbacks carry the token of the attempt they
 * belong to, so a late watchdog or error from an earlier attempt can never advance twice or fire
 * after the stream became ready, failed, or the player stopped. The watchdog is only armed while
 * another URL is left; the last URL keeps buffering or reports its own error.
 *
 * Pure Kotlin, no Android dependencies: the activity owns the timer and calls in.
 */
class StreamStartupController(private val fallback: StreamFallback) {
    private var nextToken = 0
    private var activeToken: Int? = null
    private var ready = false

    val currentUrl: String? get() = fallback.current()

    /** Starts loading the current URL as a new attempt. Returns its token and whether to arm the watchdog. */
    fun beginAttempt(): Attempt {
        val token = nextToken++
        activeToken = token
        ready = false
        return Attempt(token, fallback.hasNext())
    }

    /** The attempt became ready to play. Returns true if [token] is the active attempt. */
    fun onReady(token: Int): Boolean {
        if (token != activeToken) return false
        ready = true
        return true
    }

    /** The attempt failed. Returns whether to load the next URL, or null if [token] is stale. */
    fun onError(token: Int): Boolean? {
        if (token != activeToken) return null
        activeToken = null
        return fallback.onError()
    }

    /**
     * The watchdog for [token] fired. Returns true only if that attempt is still active, never became
     * ready, and has a next URL; the next URL is then current.
     */
    fun onWatchdog(token: Int): Boolean {
        if (token != activeToken || ready || !fallback.hasNext()) return false
        activeToken = null
        return fallback.onError()
    }

    /** Stops, exits or teardown: nothing from the current attempt counts any more. */
    fun cancel() {
        activeToken = null
    }

    /** Retry: back to the first URL, with no active attempt. */
    fun reset() {
        cancel()
        fallback.reset()
    }

    data class Attempt(val token: Int, val armWatchdog: Boolean)
}
