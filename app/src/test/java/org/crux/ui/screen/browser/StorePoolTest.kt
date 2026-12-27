package org.crux.ui.screen.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorePoolTest {
    private val pool = StorePool(listOf("a", "b"))

    @Test
    fun everyOpenPageHasAStoreToItself() {
        val one = pool.firstFree()!!
        val two = pool.take(one).firstFree()!!
        assertEquals(listOf("a", "b"), listOf(one, two))
        assertNull(pool.take(one).take(two).firstFree())
    }

    /** An app that Android ended never emptied them, and a second page may not open for weeks. */
    @Test
    fun theFirstPageLeavesNoOldStoreFull() {
        assertEquals(listOf("b"), pool.take("a").leftBehind())
        assertEquals("a store in use is never touched", emptyList<String>(), pool.take("a").take("b").leftBehind())
        assertEquals("once is enough", emptyList<String>(), pool.copy(swept = true).take("a").leftBehind())
    }

    @Test
    fun aClosedPagesStoreIsUsedAgain() {
        assertEquals("a", pool.take("a").take("b").giveBack("a").firstFree())
        assertEquals("giving back twice changes nothing", pool, pool.take("a").giveBack("a").giveBack("a"))
    }
}
