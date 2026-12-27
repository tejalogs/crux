package org.crux.ui.screen.status.action

import org.crux.data.ai.scribe.PostLimits
import org.crux.data.ai.scribe.weightedLength
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.home.LiveWebSite

/** What the walk-through of the chosen sites gets. Crux fills in the text; the person presses Post. */
internal data class CrossPostPlan(
    val sites: List<LiveWebSite>,
    val text: String,
    /** The link by itself, only when it is not in [text] or the site keeps the two apart. */
    val link: String,
) {
    companion object {
        /**
         * The walk-through adds the link below the text. A post from Crux ends in that link already, so it
         * is taken off first, or it would be there twice.
         *
         * @param title goes to Reddit, which takes the first line as the title and never lets it be changed.
         */
        fun of(
            chosen: Set<LiveWebSite>,
            text: String,
            link: String,
            title: String = "",
        ): CrossPostPlan {
            val sites = CruxPlatform.shareTargets.mapNotNull { it.site }.filter { it in chosen }
            val trimmed = text.trim()
            val before = trimmed.removeSuffix(link)
            val isLinkOnItsOwn = link.isNotBlank() && before.length < trimmed.length && before.endsWith("\n")
            return when {
                // Reddit takes the link as the post, and the text is copied for the first comment.
                sites == listOf(LiveWebSite.Reddit) -> CrossPostPlan(sites, trimmed.under(title), if (link in trimmed) link else "")
                // Instagram gets only the text, which must then name its source in full.
                isLinkOnItsOwn && LiveWebSite.Instagram !in sites -> CrossPostPlan(sites, before.trim(), link)
                else -> CrossPostPlan(sites, trimmed, "")
            }
        }
    }
}

private fun String.under(title: String): String {
    val line = title.trim().replace(Regex("\\s+"), " ")
    return if (line.isEmpty() || lineSequence().first().trim() == line) this else "$line\n\n$this"
}

/** A site that will not take a post of this length. */
internal data class SiteTooShort(
    val site: LiveWebSite,
    val used: Int,
    val limit: Int,
)

private const val MASTODON_LIMIT = 500
private const val MASTODON_LINK = 23
private const val INSTAGRAM_LIMIT = 2200
private val webLink = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

/** Which of [chosen] cannot take [text] as it is. LinkedIn's limit stands below the text field already. */
internal fun sitesTooShortFor(
    text: String,
    chosen: Set<LiveWebSite>,
): List<SiteTooShort> =
    listOf(
        SiteTooShort(LiveWebSite.X, weightedLength(text), PostLimits.SHORT),
        SiteTooShort(LiveWebSite.Mastodon, webLink.replace(text, "x".repeat(MASTODON_LINK)).letters(), MASTODON_LIMIT),
        SiteTooShort(LiveWebSite.Instagram, text.letters(), INSTAGRAM_LIMIT),
    ).filter { it.site in chosen && it.used > it.limit }

private fun String.letters(): Int = codePointCount(0, length)
