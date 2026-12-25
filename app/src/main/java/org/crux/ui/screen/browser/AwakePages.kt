package org.crux.ui.screen.browser

/**
 * The pages of Crux's browser that have a WebView now, the oldest first. Each needs a store to
 * itself and there are only a few, so a page opened after that puts the oldest one to sleep. That
 * one keeps its address and is opened again when the person comes back to it. Main thread only.
 */
internal object AwakePages {
    private var pages: List<BrowserPage> = emptyList()

    /** Finds a store for [page]; null only if none can be freed. */
    fun wake(page: BrowserPage): String? {
        pages = pages - page
        while (true) {
            val store = BrowserStores.take()
            if (store != null) {
                pages = pages + page
                return store
            }
            val oldest = pages.firstOrNull() ?: return null
            pages = pages - oldest
            oldest.sleep()
        }
    }

    fun forget(page: BrowserPage) {
        pages = pages - page
    }
}
