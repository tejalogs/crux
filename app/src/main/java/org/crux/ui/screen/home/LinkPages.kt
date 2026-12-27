package org.crux.ui.screen.home

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

/** How many covered link pages stay as they are. Each is a whole browser page, which no phone has many of to spare. */
private const val MAX_COVERED_PAGES = 3

/**
 * The visits that have a page of their own, since each keeps it while other screens lie on top. The
 * newest few covered ones stay as they are; an older one is let go, unless something on it could get
 * lost, and opens again where it was when the person comes back to it. Main thread only.
 */
internal class LinkPages {
    /** Every visit that is not over, and of them the covered ones, the latest last. */
    private var visits: List<SiteScreenPages> = emptyList()
    private var covered: List<SiteScreenPages> = emptyList()

    fun onShown(visit: SiteScreenPages) {
        visits = visits - visit + visit
        covered = covered - visit
    }

    fun onCovered(visit: SiteScreenPages) {
        if (visit !in visits) return
        covered = covered - visit + visit
        covered.dropLast(MAX_COVERED_PAGES).forEach { old ->
            old.viewModelScope.launch {
                // The page takes a moment to answer, and the person may be back on it by then.
                if (old.canSpareItsPage() && old in covered.dropLast(MAX_COVERED_PAGES)) old.rest()
            }
        }
    }

    fun onOver(visit: SiteScreenPages) {
        visits = visits - visit
        covered = covered - visit
    }

    /** The home screen ends, and with it the way back to any of them: nothing else would ever close their pages. */
    fun endAll() {
        visits.forEach(SiteScreenPages::rest)
        visits = emptyList()
        covered = emptyList()
    }
}
