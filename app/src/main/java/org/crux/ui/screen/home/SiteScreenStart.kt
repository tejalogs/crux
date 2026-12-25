package org.crux.ui.screen.home

import org.crux.ui.screen.crux.hasSession

/** Where a site's separate screen starts, and what kind of visit it is. */
internal data class SiteScreenStart(
    val url: String,
    /** A link gets a page of its own, so the home tab keeps its place; otherwise the home tab's page is shown. */
    val ownsPage: Boolean,
    /** Opened to sign in: starts on the sign-in page. */
    val forSignIn: Boolean,
    /** Closes by itself as soon as the person is signed in. */
    val closesOnSignIn: Boolean,
) {
    /** Opened for one address rather than for the feed. */
    val fromLink: Boolean get() = ownsPage
}

/** The address a link really opens: Instagram's page of nothing but Reels leads to the feed while Reels are off. */
internal fun LiveWebSite.openUrl(
    askedUrl: String,
    tweaks: Set<SiteTweak>,
): String = if (this == LiveWebSite.Instagram) instagramOpenUrl(askedUrl, tweaks, signedIn = hasSession()) else askedUrl

/** An address that is not one of [site]'s own pages is dropped, and the site opens where it usually does. */
internal fun siteScreenStart(
    site: LiveWebSite,
    initialUrl: String?,
    forSignIn: Boolean,
    signedIn: Boolean = site.hasSession(),
): SiteScreenStart {
    val asked = initialUrl?.trim().orEmpty()
    val usual = site.startUrlForSession()
    val link =
        asked
            .takeIf { it.isNotEmpty() }
            ?.let { sanitizeSiteInitialUrl(site, it) }
            ?.takeIf { it != usual || asked.equals(it, ignoreCase = true) }
    return SiteScreenStart(
        url =
            when {
                link != null -> link
                forSignIn && !signedIn -> site.loginUrl
                else -> usual
            },
        ownsPage = link != null && !forSignIn,
        forSignIn = forSignIn,
        closesOnSignIn = forSignIn || (link != null && !signedIn && LiveWebSessionState.isAuthOrLoginUrl(link)),
    )
}

/** What the arrow in a separate site screen's top bar does. */
internal enum class SiteScreenArrow { ExitVideo, PageBack, Leave }

/**
 * The arrow agrees with the phone's own Back: it closes a full-screen video first, then walks the
 * page's history, and leaves only when there is nothing left to go back to; the menu's Close leaves
 * from anywhere. While signing in it leaves at once, except from another company's sign-in page,
 * where it returns to the site's own. While a pause or a stop lies over the page ([covered]) it is
 * "Not now": the hidden page stays where it is.
 */
internal fun siteScreenArrow(
    videoShowing: Boolean,
    pageCanGoBack: Boolean,
    onExternalSignInPage: Boolean,
    signingIn: Boolean,
    covered: Boolean = false,
): SiteScreenArrow =
    when {
        covered -> SiteScreenArrow.Leave
        videoShowing -> SiteScreenArrow.ExitVideo
        onExternalSignInPage -> SiteScreenArrow.PageBack
        pageCanGoBack && !signingIn -> SiteScreenArrow.PageBack
        else -> SiteScreenArrow.Leave
    }
