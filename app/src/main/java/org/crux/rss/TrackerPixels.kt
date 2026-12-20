package org.crux.rss

import java.net.URI
import java.util.Locale

/**
 * Images in feed articles that exist only to tell the publisher (or a mail-tracking service) that
 * someone opened the post: 1x1 or 2x2 images and known beacon addresses. The reader leaves them
 * out, so opening an article never sends that read receipt; the feed list's thumbnail picker skips
 * them too, with a looser test.
 */
internal object TrackerPixels {
    private const val MAX_BEACON_SIDE_PX = 2

    /** Addresses that only ever serve read receipts. Safe to drop anywhere, even in the reader. */
    private val BEACON_HINTS =
        listOf(
            "feedburner.com/~r/",
            "feedsportal.com",
            "feeds.feedblitz.com/~/i/",
            "pixel.wp.com",
            "stats.wordpress.com",
            "medium.com/_/stat",
            "list-manage.com/track",
            "/track/open",
            "spacer.gif",
        )

    /**
     * Loose words that usually mean a beacon but also appear in real photo addresses
     * ("google-pixel.jpg", "/pixel-art/"). Used only to skip a thumbnail candidate, where a wrong
     * guess costs nothing; the reader never drops an image on these alone.
     */
    private val LOOSE_HINTS = listOf("pixel.", "/pixel", "1x1")

    /**
     * True when the reader should leave out this image: it is declared 1 or 2 pixels wide or high,
     * or its address is a known read-receipt beacon.
     */
    fun isBeacon(
        src: String,
        width: String? = null,
        height: String? = null,
    ): Boolean =
        isTiny(width, height) ||
            BEACON_HINTS.any { src.contains(it, ignoreCase = true) } ||
            isBeaconHostOrFile(src)

    /** [isBeacon], plus the loose hints: for picking a feed-list thumbnail only. */
    fun isLikelyBeacon(
        src: String,
        width: String? = null,
        height: String? = null,
    ): Boolean = isBeacon(src, width, height) || LOOSE_HINTS.any { src.contains(it, ignoreCase = true) }

    /**
     * Two strong signals that don't catch photos: a host whose first label is "pixel"
     * (pixel.quantserve.com, pixel.mathtag.com) only serves beacons, and a file named exactly
     * 1x1.gif or 1x1.png is a one-pixel image whatever size the page claims.
     */
    private fun isBeaconHostOrFile(src: String): Boolean {
        val uri = runCatching { URI(src.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val file = uri.path?.substringAfterLast('/')?.lowercase(Locale.ROOT).orEmpty()
        return host.startsWith(BEACON_HOST_PREFIX) || file in ONE_PIXEL_FILES
    }

    private const val BEACON_HOST_PREFIX = "pixel."
    private val ONE_PIXEL_FILES = setOf("1x1.gif", "1x1.png")

    private fun isTiny(
        width: String?,
        height: String?,
    ): Boolean {
        val w = width?.trim()?.removeSuffix("px")?.toIntOrNull()
        val h = height?.trim()?.removeSuffix("px")?.toIntOrNull()
        return (w != null && w <= MAX_BEACON_SIDE_PX) || (h != null && h <= MAX_BEACON_SIDE_PX)
    }
}
