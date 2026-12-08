package org.crux.rss

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.safety.Safelist

/**
 * Turns a [ParsedDiscussion] into reader HTML. Comment markup comes from third parties, so every
 * fragment goes through [sanitize]: no scripts, styles, frames, images, forms or event handlers,
 * and links only to http(s).
 */
internal object DiscussionHtmlRenderer {
    const val DEFAULT_MAX_COMMENTS = 300
    const val DEFAULT_MAX_INDENT = 4

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 60 * MINUTE_MS
    private const val DAY_MS = 24 * HOUR_MS
    private const val DAYS_PER_MONTH = 30L
    private const val DAYS_PER_YEAR = 365L

    private val SAFE_TAGS =
        arrayOf(
            "a", "b", "blockquote", "br", "code", "del", "em", "i", "li", "ol", "p", "pre",
            "s", "strike", "strong", "sub", "sup", "u", "ul",
        )

    private fun safelist(): Safelist =
        Safelist
            .none()
            .addTags(*SAFE_TAGS)
            .addAttributes("a", "href")
            .addProtocols("a", "href", "http", "https")
            .addEnforcedAttribute("a", "rel", "nofollow noopener")

    /** [html] reduced to the safe subset; blank input gives an empty string. */
    fun sanitize(html: String): String =
        if (html.isBlank()) "" else Ksoup.clean(html, safelist(), "").trim()

    fun render(
        d: ParsedDiscussion,
        labels: DiscussionLabels,
        nowMs: Long,
        maxComments: Int = DEFAULT_MAX_COMMENTS,
        maxIndent: Int = DEFAULT_MAX_INDENT,
    ): String {
        val shown = d.comments.take(maxComments.coerceAtLeast(0))
        val hidden = d.comments.size - shown.size
        return buildString {
            appendHeader(d, labels)
            if (d.comments.isEmpty()) {
                append("<p>").append(escape(labels.empty)).append("</p>")
            }
            shown.forEach { appendComment(it, labels, nowMs, maxIndent) }
            appendFooter(d, labels, hidden, shown.size)
        }
    }

    private fun StringBuilder.appendHeader(
        d: ParsedDiscussion,
        labels: DiscussionLabels,
    ) {
        d.score?.let { append("<p>").append(escape(labels.points(it))).append("</p>") }
        d.storyTextHtml?.let { append(sanitize(it)) }
        d.storyUrl?.let { appendLink(it, labels.readArticle) }
    }

    private fun StringBuilder.appendComment(
        comment: DiscussionComment,
        labels: DiscussionLabels,
        nowMs: Long,
        maxIndent: Int,
    ) {
        val levels = comment.depth.coerceIn(0, maxIndent.coerceAtLeast(0))
        repeat(levels) { append("<blockquote>") }
        val meta =
            listOfNotNull(
                comment.author,
                comment.createdAtMs?.let { ageLabel(it, nowMs) },
                comment.score?.let(labels.points),
            )
        if (meta.isNotEmpty()) {
            append("<p><strong>").append(escape(meta.first())).append("</strong>")
            meta.drop(1).forEach { append(" · ").append(escape(it)) }
            append("</p>")
        }
        append(sanitize(comment.html))
        repeat(levels) { append("</blockquote>") }
    }

    private fun StringBuilder.appendFooter(
        d: ParsedDiscussion,
        labels: DiscussionLabels,
        hidden: Int,
        shownCount: Int,
    ) {
        if (hidden <= 0 && !d.hasMorePages) return
        if (hidden > 0) append("<p>").append(escape(labels.truncated(shownCount))).append("</p>")
        d.threadUrl?.let { appendLink(it, labels.continueOn(d.site.displayName)) }
    }

    private fun StringBuilder.appendLink(
        url: String,
        text: String,
    ) {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return
        append("<p><a href=\"").append(escape(url)).append("\">").append(escape(text)).append("</a></p>")
    }

    /** Compact language-neutral age such as `5m`, `3h`, `2d`, `4mo`, `1y`; null for a future time. */
    internal fun ageLabel(
        createdAtMs: Long,
        nowMs: Long,
    ): String? {
        val diff = nowMs - createdAtMs
        if (diff < 0) return null
        val days = diff / DAY_MS
        return when {
            diff < HOUR_MS -> "${maxOf(1L, diff / MINUTE_MS)}m"
            diff < DAY_MS -> "${diff / HOUR_MS}h"
            days < DAYS_PER_MONTH -> "${days}d"
            days < DAYS_PER_YEAR -> "${days / DAYS_PER_MONTH}mo"
            else -> "${days / DAYS_PER_YEAR}y"
        }
    }

    private fun escape(text: String): String =
        text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
