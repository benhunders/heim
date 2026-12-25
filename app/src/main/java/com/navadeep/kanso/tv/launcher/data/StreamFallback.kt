package com.navadeep.kanso.tv.launcher.data

/**
 * Walks a channel's stream URLs in order. Each URL is tried once per round; [reset] starts a new
 * round from the first URL (Retry). Blank URLs and duplicates are dropped.
 */
class StreamFallback(urls: List<String>) {
    private val urls = urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    private var index = 0

    /** The URL to play now, or null when every URL has failed. */
    fun current(): String? = urls.getOrNull(index)

    /** Records that the current URL failed. Returns true if there is another URL to try. */
    fun onError(): Boolean {
        if (index < urls.size) index++
        return index < urls.size
    }

    /** Whether another URL comes after the current one. */
    fun hasNext(): Boolean = index + 1 < urls.size

    fun reset() {
        index = 0
    }

    companion object {
        /** The URL list for the player: [streamUrls] if given, else the single [streamUrl]. */
        fun urlsFor(streamUrls: List<String>?, streamUrl: String?): List<String> {
            val list = streamUrls.orEmpty().filter { it.isNotBlank() }
            return list.ifEmpty { listOfNotNull(streamUrl?.takeIf { it.isNotBlank() }) }
        }
    }
}
