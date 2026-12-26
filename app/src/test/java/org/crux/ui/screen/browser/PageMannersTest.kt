package org.crux.ui.screen.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a page may do without a finger on it, so that nobody is held on it or thrown out of it. */
class PageMannersTest {
    private var now = 1_000_000L
    private val manners = PageManners { now }

    private fun ask(
        times: Int,
        everyMs: Long,
    ) = (1..times).count {
        now += everyMs
        manners.mayAsk()
    }

    @Test
    fun aPageThatAsksAgainAndAgainIsNoLongerHeard() {
        assertEquals(PageManners.QUESTIONS_IN_A_ROW, ask(times = 50, everyMs = 2_000))
    }

    @Test
    fun whoeverTouchesThePageCanBeAskedAgain() {
        repeat(20) {
            manners.touched()
            assertEquals("a question, a second one and the thank you", 3, ask(times = 3, everyMs = 1_000))
        }
    }

    @Test
    fun aQuestionNowAndThenIsFineWithoutAFingerToo() {
        assertEquals(10, ask(times = 10, everyMs = PageManners.PAUSE_MS + 1))
    }

    @Test
    fun oneTouchIsGoodForOneFile() {
        assertFalse(manners.mayPassFileOn())
        manners.touched()
        assertTrue(manners.mayPassFileOn())
        assertFalse(manners.mayPassFileOn())
    }

    @Test
    fun aTouchIsNotGoodForAFileForEver() {
        manners.touched()
        now += 30_000
        assertTrue("a server may take its time to write the file", manners.mayPassFileOn())
        manners.touched()
        now += 10 * 60_000
        assertFalse(manners.mayPassFileOn())
    }

    @Test
    fun aRefusedFileIsSaidOncePerTouch() {
        assertTrue(manners.maySayNoFile())
        assertFalse(manners.maySayNoFile())
        manners.touched()
        assertTrue(manners.maySayNoFile())
    }
}
