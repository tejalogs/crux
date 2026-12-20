package org.crux.rss

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerPixelsTest {
    @Test
    fun knownBeaconsAreTrackers() {
        assertTrue(TrackerPixels.isTracker("https://medium.com/_/stat?event=post.clientViewed&referrerSource=full_rss"))
        assertTrue(TrackerPixels.isTracker("https://pixel.wp.com/b.gif?host=example.com"))
        assertTrue(TrackerPixels.isTracker("https://feeds.feedburner.com/~r/Example/~4/abc"))
        assertTrue(TrackerPixels.isTracker("https://feeds.feedblitz.com/~/i/12345/0/example"))
        assertTrue(TrackerPixels.isTracker("https://example.us1.list-manage.com/track/open.php?u=1"))
    }

    @Test
    fun tinyDeclaredSizesAreTrackers() {
        assertTrue(TrackerPixels.isTracker("https://cdn.example.com/a.gif", width = "1", height = "1"))
        assertTrue(TrackerPixels.isTracker("https://cdn.example.com/a.gif", width = "1px", height = null))
        assertTrue(TrackerPixels.isTracker("https://cdn.example.com/a.gif", width = null, height = "2"))
    }

    @Test
    fun realImagesAreKept() {
        assertFalse(TrackerPixels.isTracker("https://cdn.example.com/photos/cover.jpg", width = "1200", height = "800"))
        assertFalse(TrackerPixels.isTracker("https://cdn.example.com/photos/cover.jpg"))
        assertFalse(TrackerPixels.isTracker("https://cdn.example.com/photos/cover.jpg", width = "auto", height = "100%"))
    }
}
