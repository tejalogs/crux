package org.crux.ui.screen.home

/** Third-party ad and analytics hosts refused on any site set to Strict. */
internal val GLOBAL_TRACKER_HOSTS: Set<String> =
    setOf(
        "googletagmanager.com",
        "google-analytics.com",
        "analytics.google.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "scorecardresearch.com",
        "quantserve.com",
        "adsrvr.org",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "amazon-adsystem.com",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "moatads.com",
        "hotjar.com",
        "bat.bing.com",
        "clarity.ms",
        "segment.io",
        "segment.com",
        "mixpanel.com",
        "amplitude.com",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "app-measurement.com",
        "fullstory.com",
    )

internal fun hostMatchesAny(
    host: String?,
    hosts: Set<String>,
): Boolean {
    if (host.isNullOrBlank() || hosts.isEmpty()) return false
    var current = host.trim().lowercase().trimEnd('.')
    while (current.isNotEmpty()) {
        if (current in hosts) return true
        val dot = current.indexOf('.')
        if (dot < 0 || dot == current.lastIndex) return false
        current = current.substring(dot + 1)
    }
    return false
}

/** Hosts refused at this level. Standard refuses nothing, whatever the site. */
internal fun blockedHostsFor(
    site: LiveWebSite,
    level: ProtectionLevel,
): Set<String> =
    when (level) {
        ProtectionLevel.Standard -> emptySet()
        ProtectionLevel.Strict -> GLOBAL_TRACKER_HOSTS + site.trackerHosts
    }

internal fun shouldBlockHost(
    site: LiveWebSite,
    level: ProtectionLevel,
    host: String?,
): Boolean = hostMatchesAny(host, blockedHostsFor(site, level))
