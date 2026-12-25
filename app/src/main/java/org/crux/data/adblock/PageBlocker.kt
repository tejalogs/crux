package org.crux.data.adblock

import kotlinx.coroutines.flow.StateFlow

/** The kinds of request the filter lists tell apart, by the names Brave's engine uses. */
internal enum class RequestKind(
    val engineName: String,
) {
    Document("document"),
    Frame("subdocument"),
    Script("script"),
    Image("image"),
    Style("stylesheet"),
    Font("font"),
    Media("media"),
    Fetch("xmlhttprequest"),
    Ping("ping"),
    Other("other"),
}

/** One request a page makes, as far as Android's WebView tells. */
internal data class PageRequest(
    val url: String,
    /** The page the request belongs to; never empty for anything but the page itself. */
    val pageUrl: String,
    /** The likely kinds, best guess first. WebView does not say, so a request can have two. */
    val kinds: List<RequestKind>,
    /** GET, POST and so on, or empty when not known. */
    val method: String = "",
)

/** What the lists hide on a page, and the scriptlets they run in it. */
internal data class PageCosmetics(
    /** A complete style sheet, or empty. */
    val css: String,
    /** One script to run before the page's own, or empty. */
    val script: String,
    /** Selectors the lists take back on this page; passed on to [PageBlocker.moreCss]. */
    val exceptions: Set<String>,
    /** The lists ask for no general hiding on this page, so [PageBlocker.moreCss] is not needed. */
    val skipGeneral: Boolean,
) {
    companion object {
        val None: PageCosmetics = PageCosmetics(css = "", script = "", exceptions = emptySet(), skipGeneral = true)
    }
}

/** Which blocker is at work, said plainly in the app. */
internal enum class BlockerKind {
    /** Brave's ad-block engine with the public lists. */
    Brave,

    /** The built-in list of known ad and tracker addresses, until the lists are ready or when the engine is missing. */
    HostList,
}

internal data class BlockerStatus(
    val kind: BlockerKind,
    /** When the public lists were last fetched; null before the first time. */
    val listsUpdatedAtMs: Long? = null,
    /** Names of the lists in use, for the details view. */
    val lists: List<String> = emptyList(),
    /** True while lists are being fetched or built. */
    val updating: Boolean = false,
    /** This build came without the engine, so the lists would be of no use. Only known once the browser was used. */
    val engineMissing: Boolean = false,
)

/**
 * The blocker behind Crux's own browser. It never throws and never blocks the page itself: when
 * anything goes wrong the request goes through. [blocks] is called on WebView's network threads,
 * several at once; the others on any thread but the main one.
 */
internal interface PageBlocker {
    val status: StateFlow<BlockerStatus>

    fun blocks(request: PageRequest): Boolean

    /** What to hide and run on [pageUrl]. */
    fun cosmetics(pageUrl: String): PageCosmetics

    /** More CSS for the class names and ids seen on the page, from the lists' general rules. */
    fun moreCss(
        classes: Collection<String>,
        ids: Collection<String>,
        exceptions: Set<String>,
    ): String
}
