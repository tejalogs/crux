package org.crux.ui.screen.rss

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParserException
import java.io.FileNotFoundException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class OpmlImportErrorTest {
    @Test
    fun emptyFileMeansNoFeeds() {
        assertEquals(OpmlImportError.NoFeeds, opmlReadErrorOf(OpmlEmptyFileException()))
    }

    @Test
    fun oversizedFileReportsTheLimitInMegabytes() {
        assertEquals(OpmlImportError.TooLarge(5), opmlReadErrorOf(OpmlTooLargeException(5 * 1024 * 1024)))
    }

    @Test
    fun xmlParseFailureMeansNotOpml() {
        assertEquals(OpmlImportError.NotOpml, opmlReadErrorOf(XmlPullParserException("bad")))
        assertEquals(OpmlImportError.NotOpml, opmlReadErrorOf(RuntimeException(XmlPullParserException("bad"))))
    }

    @Test
    fun otherReadFailuresMeanUnreadable() {
        assertEquals(OpmlImportError.Unreadable, opmlReadErrorOf(FileNotFoundException("gone")))
        assertEquals(OpmlImportError.Unreadable, opmlReadErrorOf(SecurityException("no permission")))
        assertEquals(OpmlImportError.Unreadable, opmlReadErrorOf(IOException("boom")))
    }

    @Test
    fun importStepFailuresAreNotBlamedOnReadingTheFile() {
        assertEquals(OpmlImportError.NotOpml, opmlImportStepErrorOf(XmlPullParserException("bad")))
        assertEquals(OpmlImportError.ImportFailed, opmlImportStepErrorOf(IllegalStateException("db closed")))
    }
}
