package org.crux.rss

/**
 * Images in feed articles that exist only to tell the publisher (or a mail-tracking service) that
 * someone opened the post: 1x1 or 2x2 images and known beacon addresses. The reader leaves them
 * out, so opening an article never sends that read receipt; the feed list's thumbnail picker skips
 * them for the same reason.
 */
internal object TrackerPixels {
    private const val MAX_BEACON_SIDE_PX = 2

    private val HINTS =
        listOf(
            "feedburner.com/~r/",
            "feedsportal.com",
            "feeds.feedblitz.com/~/i/",
            "pixel.wp.com",
            "stats.wordpress.com",
            "medium.com/_/stat",
            "list-manage.com/track",
            "/track/open",
            "pixel.",
            "/pixel",
            "1x1",
            "spacer.gif",
        )

    /** True when [src] (with its declared [width] and [height] attributes, if any) is a read-receipt beacon. */
    fun isTracker(
        src: String,
        width: String? = null,
        height: String? = null,
    ): Boolean {
        val w = width?.trim()?.removeSuffix("px")?.toIntOrNull()
        val h = height?.trim()?.removeSuffix("px")?.toIntOrNull()
        if ((w != null && w <= MAX_BEACON_SIDE_PX) || (h != null && h <= MAX_BEACON_SIDE_PX)) return true
        return HINTS.any { src.contains(it, ignoreCase = true) }
    }
}
