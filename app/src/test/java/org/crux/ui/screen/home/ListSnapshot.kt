package org.crux.ui.screen.home

/**
 * The 20 Dec 2026 copy of the filter-list lines Crux mirrors for its five sites (uBlock Origin,
 * Brave first-party and EasyList), kept as a test resource so rule tests never depend on the network.
 */
internal object ListSnapshot {
    private const val RESOURCE = "rules/list-lines-snapshot.txt"

    val lines: List<String> by lazy { readTestResource(RESOURCE).lines() }

    /** What the app would take from the snapshot for [site]: the same parser the live lists go through. */
    fun communityRules(site: LiveWebSite): CommunityRules = parseCommunityRules(lines.asSequence(), site)
}

/** A file under src/test/resources, read as text. Fails loudly when it is missing. */
internal fun readTestResource(path: String): String {
    val stream = requireNotNull(ListSnapshot::class.java.classLoader?.getResourceAsStream(path)) { "missing test resource $path" }
    return stream.bufferedReader().use { it.readText() }
}
