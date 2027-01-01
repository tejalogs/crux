package org.crux.ui.screen.readinglist

import android.content.Context
import java.net.URI
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.cleanOutgoingLink
import org.crux.ui.screen.home.openLinkOutsideWebView

/** Opens a bookmark where it belongs: an article in Crux's reader, a post in its site, the rest as a page. */
internal fun openBookmarkSource(
    context: Context,
    url: String,
    platformId: String,
    onNavigate: (Route) -> Unit,
    title: String? = null,
) {
    if (url.isBlank()) return
    rssReaderRouteFor(platformId, url, title)?.let { route ->
        onNavigate(route)
        return
    }
    val cleaned = cleanOutgoingLink(url.trim())
    val host = runCatching { URI(cleaned).host?.lowercase() }.getOrNull()
    val normPlatform = platformId.lowercase().trim()
    when {
        LiveWebSite.Instagram.allows(host) || normPlatform == "instagram" -> {
            onNavigate(Route.InstagramWeb(initialUrl = cleaned))
        }

        LiveWebSite.LinkedIn.allows(host) || normPlatform == "linkedin" -> {
            onNavigate(Route.LinkedInWeb(initialUrl = cleaned))
        }

        LiveWebSite.X.allows(host) || normPlatform == "x" || normPlatform == "twitter" -> {
            onNavigate(Route.LiveWeb(site = LiveWebSite.X.name, initialUrl = cleaned))
        }

        LiveWebSite.Reddit.allows(host) || normPlatform == "reddit" -> {
            onNavigate(Route.LiveWeb(site = LiveWebSite.Reddit.name, initialUrl = cleaned))
        }

        LiveWebSite.Mastodon.allows(host) || normPlatform == "mastodon" -> {
            onNavigate(Route.LiveWeb(site = LiveWebSite.Mastodon.name, initialUrl = cleaned))
        }

        else -> {
            openLinkOutsideWebView(
                context = context,
                url = cleaned,
                clean = true,
                openInReader = normPlatform == "rss" || LiveWebPrivacyStore.get(context).settings.value.openLinksInReader,
            )
        }
    }
}
