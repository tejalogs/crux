package org.crux.ui.screen.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ListMoveTest {
    private val list = listOf("a", "b", "c", "d")

    @Test
    fun movesUpFromTheMiddle() {
        assertEquals(listOf("a", "c", "b", "d"), list.movedOneStep(2, -1))
    }

    @Test
    fun movesDownFromTheMiddle() {
        assertEquals(listOf("a", "c", "b", "d"), list.movedOneStep(1, 1))
    }

    @Test
    fun firstItemCannotMoveUp() {
        assertSame(list, list.movedOneStep(0, -1))
    }

    @Test
    fun lastItemCannotMoveDown() {
        assertSame(list, list.movedOneStep(3, 1))
    }

    @Test
    fun outOfRangeIndexIsIgnored() {
        assertSame(list, list.movedOneStep(-1, 1))
        assertSame(list, list.movedOneStep(4, -1))
        assertSame(list, list.movedOneStep(10, -1))
    }

    @Test
    fun stepsOtherThanOneAreIgnored() {
        assertSame(list, list.movedOneStep(1, 2))
        assertSame(list, list.movedOneStep(1, 0))
        assertSame(list, list.movedOneStep(2, -2))
    }

    @Test
    fun originalListIsNotChanged() {
        list.movedOneStep(1, 1)
        assertEquals(listOf("a", "b", "c", "d"), list)
    }

    @Test
    fun singleItemListNeverMoves() {
        val single = listOf("a")
        assertSame(single, single.movedOneStep(0, 1))
        assertSame(single, single.movedOneStep(0, -1))
    }
}
