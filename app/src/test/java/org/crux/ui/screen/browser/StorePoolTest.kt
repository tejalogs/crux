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

    @Test
    fun aClosedPagesStoreIsUsedAgain() {
        assertEquals("a", pool.take("a").take("b").giveBack("a").firstFree())
        assertEquals("giving back twice changes nothing", pool, pool.take("a").giveBack("a").giveBack("a"))
    }
}
