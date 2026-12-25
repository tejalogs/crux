package org.crux.ui.screen.home

import org.crux.ui.screen.crux.hasSession

// Hosts each site needs for sign-in and for its pages to work. Anything else opens outside the WebView.
private val X_ALLOWED_HOSTS =
    setOf(
        "x.com",
        "twitter.com",
        "twimg.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "gds.google.com",
        "appleid.apple.com",
        "gstatic.com",
        "recaptcha.net",
        "arkoselabs.com",
        "funcaptcha.com",
    )

private val X_EXCLUDED_SUBDOMAINS =
    setOf(
        "developer.x.com",
        "developer.twitter.com",
        "business.x.com",
        "business.twitter.com",
        "ads.x.com",
        "ads.twitter.com",
        "help.x.com",
        "help.twitter.com",
        "about.x.com",
        "about.twitter.com",
        "careers.x.com",
        "careers.twitter.com",
        "legal.x.com",
        "legal.twitter.com",
        "blog.x.com",
        "blog.twitter.com",
        "status.x.com",
        "status.twitter.com",
    )

private val LINKEDIN_ALLOWED_HOSTS =
    setOf(
        "linkedin.com",
        "licdn.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "gds.google.com",
        "appleid.apple.com",
        "gstatic.com",
        "recaptcha.net",
        "arkoselabs.com",
        "funcaptcha.com",
        "arkose.com",
    )

private val INSTAGRAM_ALLOWED_HOSTS =
    setOf(
        "instagram.com",
        "facebook.com",
        "fbcdn.net",
        "cdninstagram.com",
        "auth.meta.com",
    )

// Each site's own tracker hosts, read from what the pages really load. They are only refused when
// the site is set to Strict. Reddit's own CDNs and www.google.com stay allowed: posts and
// reCAPTCHA break without them.
private val REDDIT_TRACKER_HOSTS =
    setOf(
        "alb.reddit.com",
        "pi.reddit.com",
        "w3-reporting.reddit.com",
        "w3-reporting-nel.reddit.com",
        "events.reddit.com",
        "events.redditmedia.com",
        "error-tracking.reddit.com",
        "rlcdn.com",
        "google.co.in",
    )

private val X_TRACKER_HOSTS =
    setOf(
        "analytics.twitter.com",
        "analytics.x.com",
        "telemetry.twitter.com",
        "ads-twitter.com",
        "ads-api.twitter.com",
        "ads-api.x.com",
        "scribe.twitter.com",
        "p.twitter.com",
        "tracking.x.com",
        "caps.twitter.com",
        "monorail-edge.twitter.com",
    )

private val LINKEDIN_TRACKER_HOSTS =
    setOf(
        "px.ads.linkedin.com",
        "analytics.pointdrive.linkedin.com",
        "snap.licdn.com",
        "tracking.linkedin.com",
        "sstats.linkedin.com",
    )

private val INSTAGRAM_TRACKER_HOSTS =
    setOf(
        "connect.facebook.net",
        "logging.facebook.com",
        "pixel.facebook.com",
    )

/**
 * A real site shown as a home tab, in its own isolated WebView profile. This holds only the web
 * facts about a site. Names, brand colours and what can be posted live in `CruxPlatform`, which is
 * the one list the share and compose screens are built from.
 */
internal enum class LiveWebSite(
    val homeUrl: String,
    /** Direct sign-in flow URL so signed-out users skip splash pages and redirect chains. */
    val loginUrl: String,
    /**
     * Direct link inside this site's own settings for AI model training opt-outs, or, where the
     * site has no such page for everyone (Instagram, Reddit, Mastodon), its main privacy settings.
     */
    val aiPrivacyUrl: String,
    val tabIdSuffix: String,
    val allowedHosts: Set<String>,
    val trackerHosts: Set<String>,
    /** Instagram, X and LinkedIn are signed-in accounts, so they never block requests unless asked. */
    val defaultProtection: ProtectionLevel,
    /** Domains whose cookies belong to this site, used to sign out when profiles are unavailable. */
    val cookieDomains: Set<String>,
    /** Cookies that only exist once someone has signed in. */
    val sessionCookies: Set<String>,
    val pullToRefresh: Boolean = false,
    val smartReplies: Boolean = true,
) {
    Instagram(
        homeUrl = "https://www.instagram.com/",
        loginUrl = "https://www.instagram.com/accounts/login/",
        aiPrivacyUrl = "https://www.instagram.com/accounts/privacy_and_security/",
        tabIdSuffix = "@instagram.com",
        allowedHosts = INSTAGRAM_ALLOWED_HOSTS,
        trackerHosts = INSTAGRAM_TRACKER_HOSTS,
        defaultProtection = ProtectionLevel.Standard,
        cookieDomains = setOf("instagram.com", "facebook.com"),
        sessionCookies = setOf("sessionid", "ds_user_id"),
        smartReplies = false,
        pullToRefresh = true,
    ),
    LinkedIn(
        homeUrl = "https://www.linkedin.com/feed/",
        loginUrl = "https://www.linkedin.com/login",
        aiPrivacyUrl = "https://www.linkedin.com/mypreferences/d/settings/data-for-ai-improvement",
        tabIdSuffix = "@linkedin.com",
        allowedHosts = LINKEDIN_ALLOWED_HOSTS,
        trackerHosts = LINKEDIN_TRACKER_HOSTS,
        defaultProtection = ProtectionLevel.Standard,
        cookieDomains = setOf("linkedin.com"),
        sessionCookies = setOf("li_at"),
        pullToRefresh = true,
    ),
    X(
        homeUrl = "https://x.com/home",
        loginUrl = "https://x.com/i/flow/login",
        aiPrivacyUrl = "https://x.com/settings/grok_settings",
        tabIdSuffix = "",
        allowedHosts = X_ALLOWED_HOSTS,
        trackerHosts = X_TRACKER_HOSTS,
        defaultProtection = ProtectionLevel.Standard,
        cookieDomains = setOf("x.com", "twitter.com"),
        // Never include ct0 here: X sets ct0 as a guest CSRF cookie on every signed-out visit.
        sessionCookies = setOf("auth_token", "twid"),
        pullToRefresh = true,
    ),
    Reddit(
        // Newest first, not Reddit's ranked "Best".
        homeUrl = "https://www.reddit.com/new/",
        loginUrl = "https://www.reddit.com/login/",
        aiPrivacyUrl = "https://www.reddit.com/settings/privacy",
        tabIdSuffix = "",
        allowedHosts =
            setOf(
                "reddit.com",
                "redd.it",
                "redditmedia.com",
                "redditstatic.com",
                "accounts.google.com",
                "accounts.youtube.com",
                "gds.google.com",
                "appleid.apple.com",
                "gstatic.com",
                "recaptcha.net",
            ),
        trackerHosts = REDDIT_TRACKER_HOSTS,
        // Used signed out, so refusing trackers cannot look like a modified client to an account.
        defaultProtection = ProtectionLevel.Strict,
        cookieDomains = setOf("reddit.com", "redd.it"),
        // Never include token_v2 here: Reddit issues an anonymous token_v2 cookie to signed-out visitors.
        sessionCookies = setOf("reddit_session"),
        pullToRefresh = true,
    ),

    // Kept last: saved settings may store sites by position.
    Mastodon(
        // The root opens the home timeline when signed in and the public Explore page when not.
        homeUrl = "https://mastodon.social/",
        loginUrl = "https://mastodon.social/auth/sign_in",
        aiPrivacyUrl = "https://mastodon.social/settings/privacy",
        tabIdSuffix = "",
        allowedHosts = setOf("mastodon.social"),
        // Mastodon runs no ad or analytics trackers.
        trackerHosts = emptySet(),
        // Browsable signed out and has no anti-tamper checks, like Reddit.
        defaultProtection = ProtectionLevel.Strict,
        cookieDomains = setOf("mastodon.social"),
        // _session_id is created at sign-in (session activation); visitors only get _mastodon_session.
        sessionCookies = setOf("_session_id"),
        pullToRefresh = true,
    ),
    ;

    fun allows(host: String?): Boolean {
        val normalized = host?.lowercase()?.trimEnd('.') ?: return false
        if (this == X && normalized in X_EXCLUDED_SUBDOMAINS) return false
        return hostMatchesAny(normalized, allowedHosts)
    }

    /**
     * Strict origin rules for `WebViewCompat.addDocumentStartJavaScript` so site tweak scripts
     * only run on the platform's own HTTPS origins — never on Google/Apple OAuth, CAPTCHAs, or
     * third-party iframes.
     */
    val documentStartOriginRules: Set<String>
        get() =
            when (this) {
                Instagram -> setOf("https://instagram.com", "https://*.instagram.com")
                LinkedIn -> setOf("https://linkedin.com", "https://*.linkedin.com")
                X -> setOf("https://x.com", "https://*.x.com", "https://twitter.com", "https://*.twitter.com")
                Reddit -> setOf("https://reddit.com", "https://*.reddit.com")
                Mastodon -> setOf("https://mastodon.social", "https://*.mastodon.social")
            }

    /**
     * Initial URL to load when opening a tab or standalone screen for this site.
     * Signed-out accounts (X, Instagram, LinkedIn) open their direct login flow so they never stall
     * on splash screens or broken signed-out root pages; Reddit opens `/new/` because it works signed out.
     */
    fun startUrlForSession(): String =
        if (isSignedInAccount && !hasSession()) {
            loginUrl
        } else {
            homeUrl
        }

    /**
     * [startUrlForSession] with the person's switches: Instagram opens on the accounts they follow
     * while that switch is on. Signed out, and on every other site, nothing changes.
     */
    fun startUrlFor(tweaks: Set<SiteTweak>): String =
        if (this == Instagram) instagramStartUrl(tweaks, signedIn = hasSession()) else startUrlForSession()

    /**
     * True when [url] is the bare signed-out X/Twitter splash (`https://x.com/` or `https://x.com/?...`)
     * that fails to render login controls in Android WebView.
     */
    fun isSignedOutXRoot(url: String?): Boolean {
        if (this != X || hasSession() || url.isNullOrBlank()) return false
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (
            host != "x.com" &&
            host != "www.x.com" &&
            host != "mobile.x.com" &&
            host != "twitter.com" &&
            host != "www.twitter.com" &&
            host != "mobile.twitter.com"
        ) {
            return false
        }
        val path = uri.path?.trimEnd('/').orEmpty()
        return path.isEmpty()
    }

    /** True for the accounts whose Strict mode can look like a modified client. */
    val isSignedInAccount: Boolean
        get() = defaultProtection == ProtectionLevel.Standard

    /**
     * The site's own privacy settings pages, for the Privacy Checkup. Crux only opens these pages;
     * the person changes each setting on the site. Every URL stays on a host this site allows.
     */
    val privacyCheckup: List<PrivacyCheckupItem>
        get() = privacyCheckupFor(this)

    companion object {
        fun fromName(name: String): LiveWebSite? = entries.firstOrNull { it.name == name }
    }
}

/** Which setting a Privacy Checkup row opens. The screen maps each kind to its title and reason. */
internal enum class PrivacyCheckupKind {
    AiTraining,
    AdPersonalization,
    OffSiteActivity,
    PartnerSharing,
    Location,
    ContactsAndDiscoverability,
    InformationAndPermissions,
    AccountPrivacy,
    PrivacyAndReach,
    DownloadData,
}

/** One first-party settings page of a site. */
internal data class PrivacyCheckupItem(
    val kind: PrivacyCheckupKind,
    val url: String,
)

// Only first-party settings pages linked from each site's own help pages or settings menus.
// Meta has no AI-training opt-out for every region, so Instagram gets its privacy pages and no
// AI row. Pages that need sign-in show the site's own login first.
private fun privacyCheckupFor(site: LiveWebSite): List<PrivacyCheckupItem> =
    when (site) {
        LiveWebSite.Instagram ->
            listOf(
                PrivacyCheckupItem(PrivacyCheckupKind.AdPersonalization, "https://accountscenter.instagram.com/ad_preferences/"),
                PrivacyCheckupItem(PrivacyCheckupKind.InformationAndPermissions, "https://accountscenter.instagram.com/info_and_permissions/"),
                PrivacyCheckupItem(PrivacyCheckupKind.AccountPrivacy, site.aiPrivacyUrl),
                PrivacyCheckupItem(PrivacyCheckupKind.DownloadData, "https://accountscenter.instagram.com/info_and_permissions/dyi/"),
            )

        LiveWebSite.X ->
            listOf(
                PrivacyCheckupItem(PrivacyCheckupKind.AiTraining, site.aiPrivacyUrl),
                PrivacyCheckupItem(PrivacyCheckupKind.AdPersonalization, "https://x.com/settings/ads_preferences"),
                PrivacyCheckupItem(PrivacyCheckupKind.OffSiteActivity, "https://x.com/settings/off_twitter_activity"),
                PrivacyCheckupItem(PrivacyCheckupKind.PartnerSharing, "https://x.com/settings/data_sharing_with_business_partners"),
                PrivacyCheckupItem(PrivacyCheckupKind.Location, "https://x.com/settings/location_information"),
                PrivacyCheckupItem(PrivacyCheckupKind.ContactsAndDiscoverability, "https://x.com/settings/contacts"),
                PrivacyCheckupItem(PrivacyCheckupKind.DownloadData, "https://x.com/settings/download_your_data"),
            )

        LiveWebSite.LinkedIn ->
            listOf(
                PrivacyCheckupItem(PrivacyCheckupKind.AiTraining, site.aiPrivacyUrl),
                PrivacyCheckupItem(PrivacyCheckupKind.AdPersonalization, "https://www.linkedin.com/mypreferences/d/categories/ads"),
                PrivacyCheckupItem(
                    PrivacyCheckupKind.OffSiteActivity,
                    "https://www.linkedin.com/mypreferences/d/settings/ads-interactions-with-business",
                ),
                PrivacyCheckupItem(PrivacyCheckupKind.DownloadData, "https://www.linkedin.com/psettings/data-privacy/"),
            )

        LiveWebSite.Reddit ->
            listOf(
                PrivacyCheckupItem(PrivacyCheckupKind.AccountPrivacy, site.aiPrivacyUrl),
                PrivacyCheckupItem(PrivacyCheckupKind.DownloadData, "https://www.reddit.com/settings/data-request"),
            )

        LiveWebSite.Mastodon ->
            listOf(
                PrivacyCheckupItem(PrivacyCheckupKind.PrivacyAndReach, site.aiPrivacyUrl),
                PrivacyCheckupItem(PrivacyCheckupKind.DownloadData, "https://mastodon.social/settings/export"),
            )
    }
