package org.crux.rss

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerPixelsTest {
    @Test
    fun knownBeaconsAreTrackers() {
        assertTrue(TrackerPixels.isBeacon("https://medium.com/_/stat?event=post.clientViewed&referrerSource=full_rss"))
        assertTrue(TrackerPixels.isBeacon("https://pixel.wp.com/b.gif?host=example.com"))
        assertTrue(TrackerPixels.isBeacon("https://feeds.feedburner.com/~r/Example/~4/abc"))
        assertTrue(TrackerPixels.isBeacon("https://feeds.feedblitz.com/~/i/12345/0/example"))
        assertTrue(TrackerPixels.isBeacon("https://example.us1.list-manage.com/track/open.php?u=1"))
    }

    @Test
    fun tinyDeclaredSizesAreTrackers() {
        assertTrue(TrackerPixels.isBeacon("https://cdn.example.com/a.gif", width = "1", height = "1"))
        assertTrue(TrackerPixels.isBeacon("https://cdn.example.com/a.gif", width = "1px", height = null))
        assertTrue(TrackerPixels.isBeacon("https://cdn.example.com/a.gif", width = null, height = "2"))
    }

    @Test
    fun realImagesAreKept() {
        assertFalse(TrackerPixels.isBeacon("https://cdn.example.com/photos/cover.jpg", width = "1200", height = "800"))
        assertFalse(TrackerPixels.isBeacon("https://cdn.example.com/photos/cover.jpg"))
        assertFalse(TrackerPixels.isBeacon("https://cdn.example.com/photos/cover.jpg", width = "auto", height = "100%"))
    }

    @Test
    fun beaconHostsAndOnePixelFilesAreTrackersInTheReader() {
        assertTrue(TrackerPixels.isBeacon("https://pixel.quantserve.com/pixel/p-abc.gif"))
        assertTrue(TrackerPixels.isBeacon("https://pixel.mathtag.com/event/img?mt_id=1"))
        assertTrue(TrackerPixels.isBeacon("https://track.example.com/open/1x1.gif?u=9"))
    }

    @Test
    fun theReaderKeepsPhotosWhoseAddressMerelySaysPixel() {
        val photos =
            listOf(
                "https://cdn.example.com/reviews/google-pixel.jpg",
                "https://cdn.example.com/pixel-art/hero.png",
                "https://images.example.com/1x1.5-crop/cover.jpg",
            )
        photos.forEach { assertFalse(it, TrackerPixels.isBeacon(it, width = "800", height = "600")) }
        // The thumbnail picker may still skip them: a missed thumbnail costs nothing.
        photos.forEach { assertTrue(it, TrackerPixels.isLikelyBeacon(it)) }
    }
}
