package org.crux.ui.screen.browser

/**
 * The sites whose links always open in the person's own browser. A tapped link must not wait for
 * the settings to be read from disk, so the app's navigation keeps this copy up to date. Empty
 * until then, which only means the usual order applies.
 */
internal object PhoneSites {
    @Volatile
    var hosts: Set<String> = emptySet()
        private set

    fun update(hosts: Set<String>) {
        this.hosts = hosts.toSet()
    }
}
