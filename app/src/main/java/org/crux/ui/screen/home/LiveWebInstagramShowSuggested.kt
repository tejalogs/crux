package org.crux.ui.screen.home

import android.webkit.WebView

/** The app's word to the page that the person asked for the suggestions; [INSTAGRAM_FEED_END_JS] listens for it. */
internal val INSTAGRAM_SHOW_SUGGESTED_EVENT: String = PageMarkers.prop("rest")

/** Answers `false` when the page took the word, and `true` when nobody in it was listening. */
internal val INSTAGRAM_SHOW_SUGGESTED_JS: String =
    "document.dispatchEvent(new CustomEvent('$INSTAGRAM_SHOW_SUGGESTED_EVENT',{cancelable:true}))"

/**
 * "Show suggested posts" at the end of Instagram's feed: they show from there on, until the page is
 * loaded anew. [ShowForNow] would build the page again, which loads Instagram once more and starts at
 * the top, above everything the person has just read. So that is only the way on, [otherwise], for a
 * page that does not answer.
 */
internal fun WebView.showInstagramSuggestions(otherwise: () -> Unit) {
    evaluateJavascript(INSTAGRAM_SHOW_SUGGESTED_JS) { answer -> if (answer != "false") otherwise() }
}
