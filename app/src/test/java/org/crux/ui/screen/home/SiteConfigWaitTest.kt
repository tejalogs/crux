package org.crux.ui.screen.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FEED = "https://www.instagram.com/"
private const val PROFILE = "https://www.instagram.com/some.potter_1/"
private const val CHAT = "https://www.instagram.com/direct/t/110000000000/"
private const val CREATE = "https://www.instagram.com/create/details/"
private const val NOTICE = "https://www.instagram.com/accounts/scraping_warning/"
private const val PASSWORD = "https://www.instagram.com/accounts/password/change/"
private const val ACCOUNT_CENTRE = "https://accountscenter.instagram.com/password_and_security/"

/** When a page may be built anew for a changed setting: never where something could get lost. */
class SiteConfigWaitTest {
    /** Goes from the feed through [addresses], each inside the page, without a load. */
    private fun afterMovingThrough(vararg addresses: String): PageAfter =
        addresses.fold(FEED to PageAfter.Nothing) { (from, after), to -> to to after.on(PageEvent.Moved, from, to) }.second

    @Test
    fun onAnOrdinaryPageAChangeComesInAtOnce() {
        assertTrue(PageMoment(FEED).letsChangesIn())
        assertTrue(PageMoment("https://x.com/home").letsChangesIn())
    }

    @Test
    fun itWaitsForAnOpenSheetAndThePhotoPicker() {
        assertFalse(PageMoment(FEED, isCovered = true).letsChangesIn())
        assertFalse(PageMoment(FEED, isChoosingFile = true).letsChangesIn())
    }

    @Test
    fun itWaitsInAChatAndOnEveryPageAboutTheAccount() {
        listOf(CHAT, CREATE, NOTICE, PASSWORD, ACCOUNT_CENTRE, "https://x.com/compose/post", "https://x.com/i/flow/login", null)
            .forEach { assertFalse("$it", PageMoment(it).letsChangesIn()) }
    }

    @Test
    fun theFirstStepAwayFromAChatOrANewPostIsTooEarly() {
        listOf(CHAT, CREATE).forEach {
            assertEquals(it, PageAfter.Draft, afterMovingThrough(it))
            assertEquals("what was sent may still be on its way", PageAfter.Draft, afterMovingThrough(it, FEED))
            assertEquals("another page opened", PageAfter.Nothing, afterMovingThrough(it, FEED, PROFILE))
            assertFalse(PageMoment(FEED, afterMovingThrough(it, FEED)).letsChangesIn())
        }
    }

    @Test
    fun afterADraftALoadOpeningTheTabOrTheSheetIsEnough() {
        listOf(PageEvent.Loaded, PageEvent.Opened, PageEvent.SheetOpened).forEach {
            assertEquals("$it", PageAfter.Nothing, PageAfter.Draft.on(it, FEED, FEED))
            assertEquals("$it, still in the chat", PageAfter.Draft, PageAfter.Draft.on(it, CHAT, CHAT))
        }
    }

    @Test
    fun aNoticeIsOverOneStepAfterItWasLeft() {
        assertEquals(PageAfter.Notice, afterMovingThrough(NOTICE))
        assertEquals("the answer may still be on its way", PageAfter.Notice, afterMovingThrough(NOTICE, FEED))
        assertEquals(PageAfter.Nothing, afterMovingThrough(NOTICE, FEED, PROFILE))
        assertEquals("it is back", PageAfter.Notice, afterMovingThrough(NOTICE, FEED, NOTICE))
        assertEquals("through the steps of a check", PageAfter.Notice, afterMovingThrough(NOTICE, PASSWORD, ACCOUNT_CENTRE, FEED))
        assertEquals(PageAfter.Notice, PageAfter.Notice.on(PageEvent.SheetOpened, FEED, FEED))
        assertEquals(PageAfter.Notice, PageAfter.Notice.on(PageEvent.Loaded, NOTICE, PASSWORD))
        assertEquals(PageAfter.Notice, PageAfter.Notice.on(PageEvent.Opened, NOTICE, NOTICE))
        assertEquals(PageAfter.Nothing, PageAfter.Notice.on(PageEvent.Loaded, FEED, FEED))
        assertEquals(PageAfter.Nothing, PageAfter.Notice.on(PageEvent.Opened, FEED, FEED))
    }

    @Test
    fun aNoticeIsOverAFewSecondsAfterItWasLeft() {
        assertEquals(PageAfter.Nothing, PageAfter.Notice.on(PageEvent.Settled, FEED, FEED))
        assertEquals("never while it is open", PageAfter.Notice, PageAfter.Notice.on(PageEvent.Settled, NOTICE, NOTICE))
        assertEquals("what was sent in a chat has its own rule", PageAfter.Draft, PageAfter.Draft.on(PageEvent.Settled, FEED, FEED))
    }

    @Test
    fun aSiteThatTidiesUpItsAddressHasTakenNobodyAnywhere() {
        assertEquals(PageAfter.Notice, afterMovingThrough(NOTICE, FEED, "$FEED?variant=home"))
        assertEquals(PageAfter.Draft, afterMovingThrough(CHAT, FEED, "$FEED#top"))
        assertEquals(PageAfter.Nothing, afterMovingThrough(FEED, "$FEED?variant=home"))
    }

    @Test
    fun aChosenPhotoIsLikeADraft() {
        val wait = ChangeWait()
        wait.onFileChooser()
        wait.on(PageEvent.Opened, FEED)
        assertTrue("coming back from the picker comes before its answer", wait.isChoosingFile)
        wait.onFileChooserClosed(gotFiles = true)
        assertFalse(PageMoment(FEED, wait.after).letsChangesIn())
        listOf(PageEvent.Opened, PageEvent.SheetOpened).forEach {
            wait.on(it, FEED)
            assertFalse("$it: the photo has not been sent yet", PageMoment(FEED, wait.after).letsChangesIn())
        }
        wait.on(PageEvent.Moved, FEED, PROFILE)
        assertTrue("the person has moved on", PageMoment(PROFILE, wait.after).letsChangesIn())
        wait.onFileChooserClosed(gotFiles = true)
        wait.on(PageEvent.Loaded, FEED)
        assertTrue(PageMoment(FEED, wait.after).letsChangesIn())
        wait.onFileChooser()
        wait.onFileChooserClosed(gotFiles = false)
        assertFalse(wait.isChoosingFile)
    }

    @Test
    fun aPageLeftAloneEndsAboveTheDock() {
        assertEquals(72, roomBelowPage(isLeftAlone = true, dockOverlap = 72.dp).value.toInt())
        assertEquals(0, roomBelowPage(isLeftAlone = false, dockOverlap = 72.dp).value.toInt())
    }
}
