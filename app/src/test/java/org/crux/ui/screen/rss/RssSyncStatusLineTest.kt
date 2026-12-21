package org.crux.ui.screen.rss

import org.crux.rss.RssSyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RssSyncStatusLineTest {
    private val at = 1_700_000_000_000L

    @Test
    fun nothingExtraWhileSyncingOrBeforeTheFirstSync() {
        assertNull(rssSyncStatusLine(RssSyncStatus(syncing = true, totalFeeds = 3, lastSyncedAt = at, errorCount = 2)))
        assertNull(rssSyncStatusLine(RssSyncStatus()))
    }

    @Test
    fun cleanSyncShowsWhenItFinished() {
        assertEquals(
            RssSyncStatusLine.Updated(at),
            rssSyncStatusLine(RssSyncStatus(syncedFeeds = 3, totalFeeds = 3, lastSyncedAt = at)),
        )
    }

    @Test
    fun partialFailureCountsTheFailedFeeds() {
        assertEquals(
            RssSyncStatusLine.SomeFailed(failed = 2, at = at),
            rssSyncStatusLine(RssSyncStatus(syncedFeeds = 5, totalFeeds = 5, lastSyncedAt = at, errorCount = 2)),
        )
    }

    @Test
    fun everyFeedFailingIsReportedAsAllFailed() {
        assertEquals(
            RssSyncStatusLine.AllFailed,
            rssSyncStatusLine(RssSyncStatus(syncedFeeds = 4, totalFeeds = 4, lastSyncedAt = at, errorCount = 4)),
        )
    }

    @Test
    fun aSingleFailedFeedIsNamedAsOneFeedNotAsOffline() {
        assertEquals(
            RssSyncStatusLine.SomeFailed(failed = 1, at = null),
            rssSyncStatusLine(RssSyncStatus(syncedFeeds = 1, totalFeeds = 1, lastSyncedAt = at, errorCount = 1)),
        )
    }
}
