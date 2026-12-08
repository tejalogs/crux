package org.crux.rss

import java.net.URI

/** The only two sites whose comment pages Crux renders as a Discussion. */
internal enum class DiscussionSite(
    val displayName: String,
    val host: String,
) {
    HACKER_NEWS("Hacker News", "news.ycombinator.com"),
    LOBSTERS("Lobsters", "lobste.rs"),
}

/** Localised strings the discussion renderer needs; built from app resources by the caller. */
internal data class DiscussionLabels(
    val siteLine: (String) -> String,
    val points: (Int) -> String,
    val empty: String,
    val truncated: (Int) -> String,
    val continueOn: (String) -> String,
    val readArticle: String,
)

internal data class DiscussionDocument(
    val document: RssDocument,
    val commentCount: Int?,
    val score: Int?,
)

private val LOBSTERS_STORY_PATH = Regex("^/s/([a-z0-9]{6})(?:/.*)?$")
private val DIGITS = Regex("^[0-9]{1,18}$")

private fun httpsUriOrNull(url: String?): URI? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (uri.rawUserInfo != null) return null
    return uri
}

/** Item id of `https://news.ycombinator.com/item?id=N`, or null for any other shape. */
internal fun hackerNewsItemId(url: String?): Long? {
    val uri = httpsUriOrNull(url) ?: return null
    if (!uri.host.equals(DiscussionSite.HACKER_NEWS.host, ignoreCase = true)) return null
    if (uri.path != "/item") return null
    val idText =
        uri.rawQuery
            ?.split('&')
            ?.firstNotNullOfOrNull { part ->
                val key = part.substringBefore('=')
                if (key == "id" && part.contains('=')) part.substringAfter('=') else null
            }
            ?: return null
    if (!DIGITS.matches(idText)) return null
    return idText.toLongOrNull()
}

/** Six-character story id of `https://lobste.rs/s/{id}[/slug]`, or null. */
internal fun lobstersShortId(url: String?): String? {
    val uri = httpsUriOrNull(url) ?: return null
    if (!uri.host.equals(DiscussionSite.LOBSTERS.host, ignoreCase = true)) return null
    return LOBSTERS_STORY_PATH.matchEntire(uri.path.orEmpty())?.groupValues?.get(1)
}

internal fun hackerNewsItemUrl(id: Long): String = "https://news.ycombinator.com/item?id=$id"

internal fun lobstersStoryJsonUrl(shortId: String): String = "https://lobste.rs/s/$shortId.json"

/**
 * The discussion site when [url] is a story page there (an HN `item?id=N` or a Lobsters `/s/{id}`),
 * else null. Host match is exact, https only.
 */
internal fun discussionSiteOf(url: String?): DiscussionSite? =
    when {
        hackerNewsItemId(url) != null -> DiscussionSite.HACKER_NEWS
        lobstersShortId(url) != null -> DiscussionSite.LOBSTERS
        else -> null
    }
