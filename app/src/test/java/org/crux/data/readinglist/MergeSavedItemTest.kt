package org.crux.data.readinglist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeSavedItemTest {
    private fun item(
        text: String,
        title: String = "T",
        media: List<String> = emptyList(),
        saved: Long = 1L,
        note: String = "",
    ) = ReadingListItem(
        id = "https://x.com/feed",
        title = title,
        authorName = "A",
        contentText = text,
        sourceUrl = "https://x.com/feed",
        platformId = "x",
        savedAtTimestamp = saved,
        mediaUrls = media,
        note = note,
    )

    @Test
    fun snippetResaveKeepsStoredBody() {
        val old = item("Full long article body here", media = listOf("m"), saved = 5)
        val merged = mergeSavedItem(old, item("Full long…", note = "n", saved = 9))
        assertEquals("Full long article body here", merged.contentText)
        assertEquals(listOf("m"), merged.mediaUrls)
        assertEquals(5L, merged.savedAtTimestamp)
        assertEquals("n", merged.note)
    }

    @Test
    fun titleFallbackKeepsOldBody() {
        val old = item("Some body")
        val merged = mergeSavedItem(old, item("Headline", title = "Headline"))
        assertEquals("Some body", merged.contentText)
    }

    @Test
    fun longerPrefixBodyUpgrades() {
        val merged = mergeSavedItem(item("Short"), item("Short and now much longer"))
        assertEquals("Short and now much longer", merged.contentText)
    }

    @Test
    fun differentPostWithSameIdOverwrites() {
        val old = item("Post A text", media = listOf("a.jpg"), saved = 5)
        val new = item("Totally different post B", title = "B", saved = 9)
        val merged = mergeSavedItem(old, new)
        assertEquals(new, merged)
        assertTrue(merged.mediaUrls.isEmpty())
    }

    @Test
    fun isSameContentRejectsUnrelatedText() {
        assertFalse(isSameContent(item("alpha"), item("beta")))
        assertTrue(isSameContent(item("alpha"), item("alpha")))
    }
}
