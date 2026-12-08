package org.crux.rss

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** One item of the official Hacker News Firebase API (`v0/item/{id}.json`). */
@Serializable
internal data class HnItem(
    val id: Long,
    val type: String? = null,
    val by: String? = null,
    val time: Long? = null,
    val title: String? = null,
    val url: String? = null,
    val text: String? = null,
    val score: Int? = null,
    val descendants: Int? = null,
    val dead: Boolean = false,
    val deleted: Boolean = false,
)

/** Pure parsers for the Hacker News Firebase API. */
internal object HackerNewsApiParser {
    const val DEFAULT_MIN_SCORE = 150
    const val DEFAULT_MIN_COMMENTS = 20
    private const val SNIPPET_CHARS = 260

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    /** The first [limit] ids of a `beststories.json` body; empty when the body is not an id array. */
    fun parseIdList(
        json: String,
        limit: Int,
    ): List<Long> =
        runCatching {
            val array = this.json.parseToJsonElement(json) as? JsonArray ?: return emptyList()
            array.mapNotNull { (it as? JsonPrimitive)?.takeUnless { p -> p.isString }?.longOrNull }.take(limit.coerceAtLeast(0))
        }.getOrDefault(emptyList())

    /** The item in [json], or null for malformed JSON, `null` (deleted item) or a body without an id. */
    fun parseItem(json: String): HnItem? =
        runCatching { this.json.decodeFromString(HnItem.serializer(), json) }.getOrNull()

    /**
     * Maps a story that passes the score and comment floors to a feed article, else null.
     * A story without an external url (Ask HN) links to its own discussion page.
     */
    fun toParsedArticle(
        item: HnItem,
        minScore: Int = DEFAULT_MIN_SCORE,
        minComments: Int = DEFAULT_MIN_COMMENTS,
    ): ParsedArticle? {
        if (item.type != "story" || item.dead || item.deleted) return null
        val score = item.score ?: return null
        val comments = item.descendants ?: return null
        if (score < minScore || comments < minComments) return null
        val title = item.title?.let(RssFeedParser::cleanTitle)?.takeIf { it.isNotBlank() } ?: return null
        val itemUrl = hackerNewsItemUrl(item.id)
        val external = item.url?.trim()?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        val body = item.text?.takeIf { it.isNotBlank() }
        return ParsedArticle(
            externalId = itemUrl,
            title = title,
            link = external ?: itemUrl,
            author = item.by?.takeIf { it.isNotBlank() },
            summaryHtml = body,
            snippet = RssFeedParser.summarizeText(body, SNIPPET_CHARS),
            imageUrl = null,
            publishedAt = (item.time ?: 0L) * 1000L,
            commentsUrl = itemUrl,
            commentCount = comments,
            score = score,
            wordCount = countWordsInHtml(body),
        )
    }
}
