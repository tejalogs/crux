package org.crux.ui.screen.browser

import android.content.Intent
import androidx.core.net.toUri

/** Where an `intent:` link says to go when the app it asks for is not there. */
private const val FALLBACK_EXTRA = "browser_fallback_url"

/** A link on a page that asks for another app. */
internal data class AppLink(
    /** What the app gets, or null when no app may get it. */
    val intent: Intent?,
    /** The web page to show when no app takes it. */
    val page: String?,
)

/**
 * Reads a link that is no web page: `mailto:`, `market:`, an app's own scheme or an `intent:`. A
 * page writes these, so nothing it says is passed on but the address itself and which app it means:
 * no extras, no flags, no named screen inside an app, no other action than to view. Crux itself is
 * never the target ([ownPackage]).
 */
internal fun readAppLink(
    url: String,
    ownPackage: String,
): AppLink {
    val link = url.trim()
    if (!link.startsWith("intent:", ignoreCase = true)) return AppLink(view(link, null), null)
    val asked = runCatching { Intent.parseUri(link, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return AppLink(null, null)
    val address = asked.dataString
    val target = asked.`package`?.takeUnless { it == ownPackage }
    val mayBeSent = asked.`package` != ownPackage && (asked.action == null || asked.action == Intent.ACTION_VIEW)
    val fallback = runCatching { asked.getStringExtra(FALLBACK_EXTRA) }.getOrNull()?.let(::secureAddress)
    val page = fallback ?: address?.let(::secureAddress)
    return AppLink(address?.takeIf { mayBeSent }?.let { view(it, target) }, page)
}

/** A web address is only sent to an app the link names; without one it is simply a page. */
private fun view(
    address: String,
    target: String?,
): Intent? {
    val scheme = address.substringBefore(':', "")
    // One `intent:` inside another is no address any app knows, only a way round these checks.
    val allowed = if (secureAddress(address) != null) target != null else isAppScheme(scheme) && !scheme.equals("intent", ignoreCase = true)
    if (!allowed) return null
    return Intent(Intent.ACTION_VIEW, address.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(target)
}
