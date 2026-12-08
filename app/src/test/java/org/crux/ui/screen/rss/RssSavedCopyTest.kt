package org.crux.ui.screen.rss

import org.crux.data.readinglist.ReadingListItem
import org.crux.rss.RssDocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RssSavedCopyTest {
    private fun item(
        platformId: String = "rss",
        contentHtml: String? = "<p>Saved essay</p>",
    ) = ReadingListItem(
        id = "https://example.com/essay",
        title = "An essay",
        authorName = "Jane Writer",
        authorHandle = "rss",
        contentText = "Saved essay",
        contentHtml = contentHtml,
        sourceUrl = "https://example.com/essay",
        platformId = platformId,
        savedAtTimestamp = 1_000L,
    )

    @Test
    fun missingItemGivesNoDocument() {
        assertNull(savedCopyDocument(null))
    }

    @Test
    fun itemWithoutSavedHtmlGivesNoDocument() {
        assertNull(savedCopyDocument(item(contentHtml = null)))
        assertNull(savedCopyDocument(item(contentHtml = "   ")))
    }

    @Test
    fun itemFromAnotherPlatformGivesNoDocument() {
        assertNull(savedCopyDocument(item(platformId = "twitter")))
    }

    @Test
    fun savedItemBecomesAnOfflineCacheDocument() {
        val doc = savedCopyDocument(item())
        assertNotNull(doc)
        assertEquals("An essay", doc?.title)
        assertEquals("<p>Saved essay</p>", doc?.contentHtml)
        assertEquals("Saved essay", doc?.textContent)
        assertEquals("Jane Writer", doc?.byline)
        assertEquals(RssDocumentSource.OfflineCache, doc?.source)
    }
}
