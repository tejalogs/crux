package org.crux.ui.screen.readinglist

import org.crux.ui.route.Route

/**
 * Reading-list items saved from RSS reopen in Crux's own reader. No HTML goes in the route (Bundle size
 * limit); the reader finds the saved copy itself by URL. Null for every other platform or a blank URL.
 */
internal fun rssReaderRouteFor(
    platformId: String,
    url: String,
    title: String?,
): Route.Rss.Detail? {
    if (!platformId.trim().equals("rss", ignoreCase = true)) return null
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return null
    return Route.Rss.Detail(url = trimmed, title = title?.takeIf { it.isNotBlank() })
}
