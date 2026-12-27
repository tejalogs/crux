package org.crux.ui.screen.status.action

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
         */
        fun of(
            chosen: Set<LiveWebSite>,
            text: String,
            link: String,
        ): CrossPostPlan {
            val sites = CruxPlatform.shareTargets.mapNotNull { it.site }.filter { it in chosen }
            val trimmed = text.trim()
            val before = trimmed.removeSuffix(link)
            val isLinkOnItsOwn = link.isNotBlank() && before.length < trimmed.length && before.endsWith("\n")
            return when {
                // Reddit takes the link as the post, and the text is copied for the first comment.
                sites == listOf(LiveWebSite.Reddit) && link in trimmed -> CrossPostPlan(sites, trimmed, link)
                // Instagram gets only the text, which must then name its source in full.
                isLinkOnItsOwn && LiveWebSite.Instagram !in sites -> CrossPostPlan(sites, before.trim(), link)
                else -> CrossPostPlan(sites, trimmed, "")
            }
        }
    }
}
