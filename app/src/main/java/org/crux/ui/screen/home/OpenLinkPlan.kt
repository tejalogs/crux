package org.crux.ui.screen.home

import android.content.Intent

/** Longest link accepted from another app; anything longer is more likely abuse than a real post link. */
internal const val MAX_INCOMING_LINK_LENGTH = 2048

private val WEB_LINK_IN_TEXT = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

// Share text often ends a link with punctuation or a closing bracket that is not part of it.
private const val TRAILING_PUNCTUATION = ".,;:!?)]}>\"'"

/** What to do with a link another app handed to Crux. */
internal sealed interface OpenLinkPlan {
    /** One of the five sites: open the matching tab at [link] (already cleaned). */
    data class OpenInCrux(
        val link: String,
    ) : OpenLinkPlan

    /** Any other web link: the default browser, never inside Crux. */
    data class OpenInBrowser(
        val url: String,
    ) : OpenLinkPlan

    /** Not a plain web link (wrong scheme, empty, too long): nothing is opened. */
    data object Rejected : OpenLinkPlan
}

/**
 * Finds the one link to open. A tapped link (VIEW) is the intent data; shared text (SEND) may
 * hold prose around several links, so the first http(s) one wins. Returns null when there is none.
 */
internal fun extractIncomingLink(
    action: String?,
    dataString: String?,
    extraText: String?,
): String? {
    val candidate =
        when (action) {
            Intent.ACTION_VIEW -> dataString?.trim()
            Intent.ACTION_SEND ->
                extraText?.let { WEB_LINK_IN_TEXT.find(it)?.value?.trimEnd { ch -> ch in TRAILING_PUNCTUATION } }
            else -> null
        }
    return candidate?.takeIf { it.isNotEmpty() && it.length <= MAX_INCOMING_LINK_LENGTH }
}

/**
 * Decides how a link from another app opens. Only http and https are accepted, so javascript:,
 * intent:, file:, content: and crux:// never get past here. Tracking parameters are removed by
 * [resolveLinkTarget], the same path every other link in the app takes.
 */
internal fun planOpenLink(
    action: String?,
    dataString: String?,
    extraText: String?,
): OpenLinkPlan {
    val link = extractIncomingLink(action, dataString, extraText) ?: return OpenLinkPlan.Rejected
    if (!link.startsWith("http://", ignoreCase = true) && !link.startsWith("https://", ignoreCase = true)) {
        return OpenLinkPlan.Rejected
    }
    return when (val target = resolveLinkTarget(link)) {
        is LinkTarget.LiveWebScreen -> target.route.initialLink()?.let { OpenLinkPlan.OpenInCrux(it) } ?: OpenLinkPlan.Rejected
        is LinkTarget.SystemBrowser -> OpenLinkPlan.OpenInBrowser(target.url)
        is LinkTarget.InternalDeepLink, LinkTarget.Invalid -> OpenLinkPlan.Rejected
    }
}
