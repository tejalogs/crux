package org.crux.rss

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** One comment of a discussion. [html] is the site's raw markup and must be sanitised before display. */
internal data class DiscussionComment(
    val author: String?,
    val depth: Int,
    val html: String,
    val score: Int? = null,
    val createdAtMs: Long? = null,
)

internal data class ParsedDiscussion(
    val site: DiscussionSite,
    val title: String,
    val storyUrl: String?,
    val storyTextHtml: String?,
    val score: Int?,
    val commentCount: Int?,
    val comments: List<DiscussionComment>,
    val hasMorePages: Boolean,
    /** The discussion page on the site itself, for "continue on" links. */
    val threadUrl: String? = null,
)

@Serializable
private data class LobstersStoryJson(
    val title: String = "",
    val url: String? = null,
    val score: Int? = null,
    @SerialName("comment_count") val commentCount: Int? = null,
    val description: String? = null,
    @SerialName("comments_url") val commentsUrl: String? = null,
    @SerialName("short_id_url") val shortIdUrl: String? = null,
    val comments: List<LobstersCommentJson> = emptyList(),
)

@Serializable
private data class LobstersCommentJson(
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("is_moderated") val isModerated: Boolean = false,
    val score: Int? = null,
    val comment: String = "",
    val depth: Int = 0,
    @SerialName("commenting_user") val commentingUser: JsonElement? = null,
)

/** Pure parsers for the Hacker News item page and the Lobsters story JSON. */
internal object DiscussionParser {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    private val COMMENT_COUNT = Regex("(\\d+)[\\s\\u00a0]+comments?", RegexOption.IGNORE_CASE)
    private val DIGITS = Regex("(\\d+)")
    private val DELETED_BODIES = setOf("[deleted]", "[flagged]", "[dead]")

    /** Parses an HN `item?id=N` page; throws [IllegalStateException] when it has no story title. */
    fun parseHackerNewsItemPage(
        html: String,
        pageUrl: String,
    ): ParsedDiscussion {
        val doc = Ksoup.parse(html, pageUrl)
        val titleLink = doc.selectFirst("span.titleline > a")
        val title = titleLink?.text()?.trim().orEmpty()
        check(title.isNotEmpty()) { "Not a Hacker News item page" }
        val href = titleLink?.absUrl("href").orEmpty()
        val storyUrl = href.takeIf { it.startsWith("http", ignoreCase = true) && hackerNewsItemId(it) == null }
        val itemId = hackerNewsItemId(pageUrl)
        return ParsedDiscussion(
            site = DiscussionSite.HACKER_NEWS,
            title = title,
            storyUrl = storyUrl,
            storyTextHtml = doc.selectFirst("div.toptext")?.html()?.takeIf { it.isNotBlank() },
            score = doc.selectFirst("span.score")?.text()?.let { DIGITS.find(it)?.value?.toIntOrNull() },
            commentCount = hackerNewsCommentCount(doc),
            comments = doc.select("tr.athing.comtr").mapNotNull(::hackerNewsComment),
            hasMorePages = doc.selectFirst("a.morelink") != null,
            threadUrl = itemId?.let(::hackerNewsItemUrl),
        )
    }

    private fun hackerNewsCommentCount(doc: Document): Int? {
        val subtext = doc.selectFirst("td.subtext") ?: return null
        subtext.select("a").forEach { link ->
            COMMENT_COUNT.find(link.text())?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
            if (link.text().trim().equals("discuss", ignoreCase = true)) return 0
        }
        return null
    }

    private fun hackerNewsComment(row: Element): DiscussionComment? {
        val body = row.selectFirst("div.commtext")?.html()?.trim().orEmpty()
        val plain = row.selectFirst("div.commtext")?.text()?.trim().orEmpty()
        if (plain.isEmpty() || plain.lowercase() in DELETED_BODIES) return null
        val depth = row.selectFirst("td.ind")?.attr("indent")?.toIntOrNull() ?: 0
        val author =
            row.selectFirst("a.hnuser")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: row.selectFirst("span.comhead a[href^='user?id=']")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        return DiscussionComment(
            author = author,
            depth = depth.coerceAtLeast(0),
            html = body,
            createdAtMs = parseHackerNewsAge(row.selectFirst("span.age")?.attr("title")),
        )
    }

    /** HN writes `2026-12-06T13:36:11` (UTC), sometimes followed by the unix time. */
    internal fun parseHackerNewsAge(title: String?): Long? {
        val parts = title?.trim()?.split(' ')?.filter { it.isNotEmpty() } ?: return null
        parts.getOrNull(1)?.toLongOrNull()?.let { return it * 1000L }
        val iso = parts.firstOrNull() ?: return null
        return runCatching { LocalDateTime.parse(iso).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    }

    /** Parses the body of `https://lobste.rs/s/{id}.json`; throws on malformed JSON. */
    fun parseLobstersStoryJson(body: String): ParsedDiscussion {
        val story = json.decodeFromString(LobstersStoryJson.serializer(), body)
        check(story.title.isNotBlank()) { "Not a Lobsters story" }
        val comments =
            story.comments
                .filterNot { it.isDeleted || it.isModerated || it.comment.isBlank() }
                .map {
                    DiscussionComment(
                        author = lobstersUser(it.commentingUser),
                        depth = it.depth.coerceAtLeast(0),
                        html = it.comment,
                        score = it.score,
                        createdAtMs = runCatching { OffsetDateTime.parse(it.createdAt).toInstant().toEpochMilli() }.getOrNull(),
                    )
                }
        return ParsedDiscussion(
            site = DiscussionSite.LOBSTERS,
            title = story.title.trim(),
            storyUrl = story.url?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) },
            storyTextHtml = story.description?.takeIf { it.isNotBlank() },
            score = story.score,
            commentCount = story.commentCount ?: story.comments.size,
            comments = comments,
            hasMorePages = false,
            threadUrl = (story.commentsUrl ?: story.shortIdUrl)?.takeIf { lobstersShortId(it) != null },
        )
    }

    private fun lobstersUser(element: JsonElement?): String? =
        when (element) {
            is JsonPrimitive -> element.content
            is JsonObject -> (element["username"] as? JsonPrimitive)?.content
            else -> null
        }?.takeIf { it.isNotBlank() && it != "null" }
}
