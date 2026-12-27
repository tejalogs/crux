package org.crux.ui.screen.browser

/** What the middle of the browser shows. */
internal enum class BrowserPane {
    /** Opened without an address: a field to type one. */
    Start,
    Page,

    /** The page could not be loaded. */
    NoAnswer,

    /** An http link whose site gave no answer over https. Crux loads nothing unencrypted. */
    NotEncrypted,

    /** The site could not prove that it is the one the address names. */
    BadCertificate,

    /** Android ended the page. It comes back when the person asks. */
    Ended,

    /** This phone's WebView cannot keep a page apart from the signed-in sites, or is missing. */
    Unavailable,
    ;

    /** The address is one Crux will not open, which the bar says in words. */
    val isUnsafe: Boolean get() = this == NotEncrypted || this == BadCertificate
}

/** One page of Crux's browser as the screen draws it. */
internal data class BrowserState(
    val pane: BrowserPane = BrowserPane.Start,
    /** The page on screen, or the one being opened while there is none. */
    val address: String? = null,
    /** The address as its link was written, which the person's own browser gets if it was http. */
    val link: String? = null,
    val title: String = "",
    /** How far the page has loaded, 0 to 100; null when nothing is loading. */
    val progress: Int? = null,
    val canGoBack: Boolean = false,
    val blocking: Blocking = Blocking.On,
    /** The page asks for a password, or its address is one for signing in. */
    val looksLikeSignIn: Boolean = false,
    /** A page can be seen. Until then there is only the wish to go there, and its connection proves nothing yet. */
    val visible: Boolean = false,
    /**
     * Not null once nothing is left to show here: the browser closes, and only then the first of
     * these ways that works is opened. Empty when another app already has the link.
     */
    val leaving: List<LinkWay>? = null,
) {
    /** What to hand to another browser. */
    val outsideAddress: String? get() = link?.takeIf { pane.isUnsafe } ?: address

    /** A page is there and came over an encrypted connection. This browser loads no other, but a page can empty itself. */
    val isSecure: Boolean get() = visible && pane == BrowserPane.Page && site.isNotEmpty()

    /** The site by the name people know, such as `example.com`. */
    val site: String get() = siteName(address)
}
