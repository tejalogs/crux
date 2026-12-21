package org.crux.ui.screen.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** The notes and snackbar over a live tab must sit above the shown dock, not under it. */
class LiveWebNotesPaddingTest {
    @Test
    fun theShownDockAddsItsOverlap() {
        assertEquals(120.dp, liveTabNotesBottomPadding(pageBottom = 48.dp, dockOverlap = 72.dp))
    }

    @Test
    fun noDockLeavesThePageBottomAlone() {
        assertEquals(48.dp, liveTabNotesBottomPadding(pageBottom = 48.dp, dockOverlap = 0.dp))
    }

    @Test
    fun aNegativeOverlapIsIgnored() {
        assertEquals(24.dp, liveTabNotesBottomPadding(pageBottom = 24.dp, dockOverlap = (-10).dp))
    }
}
