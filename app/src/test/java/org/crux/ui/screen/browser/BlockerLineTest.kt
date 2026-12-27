package org.crux.ui.screen.browser

import org.crux.data.adblock.BlockerKind
import org.crux.data.adblock.BlockerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sheet names the blocker that is really at work and offers only what helps. */
class BlockerLineTest {
    private val builtIn = BlockerStatus(BlockerKind.HostList)
    private val brave = BlockerStatus(BlockerKind.Brave, listsUpdatedAtMs = 1)

    @Test
    fun theFullListsNeedNothingFromThePerson() {
        assertEquals(BlockerLine.Brave, blockerLine(brave, comeByThemselves = true, failed = false))
        assertEquals("an update in the background is no news", BlockerLine.Brave, blockerLine(brave.copy(updating = true), true, false))
        assertFalse(BlockerLine.Brave.offersLists)
    }

    @Test
    fun theBuiltInListSaysHowTheFullOnesWouldCome() {
        assertEquals(BlockerLine.BuiltInForNow, blockerLine(builtIn, comeByThemselves = true, failed = false))
        assertEquals(BlockerLine.BuiltInOnly, blockerLine(builtIn, comeByThemselves = false, failed = false))
        assertEquals(BlockerLine.Failed, blockerLine(builtIn, comeByThemselves = true, failed = true))
        listOf(BlockerLine.BuiltInForNow, BlockerLine.BuiltInOnly, BlockerLine.Failed).forEach { assertTrue("$it", it.offersLists) }
    }

    /** A build made without Rust. Fetching would fail for ever, so it is neither promised nor offered. */
    @Test
    fun aBuildWithoutTheEnginePromisesNoLists() {
        val without = builtIn.copy(engineMissing = true)
        listOf(true, false).forEach { byThemselves ->
            assertEquals(BlockerLine.BuiltInForGood, blockerLine(without, comeByThemselves = byThemselves, failed = false))
        }
        assertEquals("also right after the button was tapped", BlockerLine.BuiltInForGood, blockerLine(without, comeByThemselves = true, failed = true))
        assertFalse(BlockerLine.BuiltInForGood.offersLists)
    }

    @Test
    fun theListsAreNamedOncePerPublisher() {
        val lists = listOf("EasyList", "EasyPrivacy", "uBlock filters", "uBlock filters – Privacy", "Brave Unbreak", "EasyList – Cookie Notices")
        assertEquals("EasyList, EasyPrivacy, uBlock filters, Brave Unbreak", listNames(lists))
    }

    @Test
    fun whileTheListsAreOnTheirWayThereIsNoButton() {
        val line = blockerLine(builtIn.copy(updating = true), comeByThemselves = true, failed = true)
        assertEquals(BlockerLine.Getting, line)
        assertFalse(line.offersLists)
    }
}
