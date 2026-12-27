package org.crux.ui.screen.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sums behind the dock: nothing in it may get smaller than a finger needs. */
class SiteSheetDockTest {
    @Test
    fun pillsShareTheWidthOnlyWhileEachStaysWideEnough() {
        assertTrue(fitsWithoutScrolling(iconOnly = true, tabCount = 5, width = 240.dp))
        assertFalse(fitsWithoutScrolling(iconOnly = true, tabCount = 5, width = 239.dp))
        // A narrow phone with seven tabs and three buttons beside them.
        assertFalse(fitsWithoutScrolling(iconOnly = true, tabCount = 7, width = 149.dp))
        assertTrue("a tablet's dock has room for all", fitsWithoutScrolling(iconOnly = true, tabCount = 7, width = 500.dp))
    }

    @Test
    fun aStripThatScrollsShowsHalfAPillAtItsEnd() {
        for (width in 120..600) {
            val pill = scrollingPillWidth(width.dp)
            assertTrue("$width", pill >= DOCK_TOUCH_SIZE)
            val inSight = width.dp / pill
            assertEquals("$width: $inSight pills", 0.5f, inSight - inSight.toInt(), 0.01f)
        }
        assertEquals("too narrow for one and a half", DOCK_TOUCH_SIZE, scrollingPillWidth(50.dp))
    }

    @Test
    fun theSelectedPillIsWhollyInSightAndTheStripNeverLooksLikeItEndsThere() {
        for (inSight in listOf(2.5f, 3.5f, 4.5f, 5.5f)) {
            for (count in (inSight + 1).toInt()..12) {
                for (index in 0 until count) {
                    val from = pillsScrolledPast(index, count, inSight)
                    val to = from + inSight
                    val what = "$index of $count, $inSight in sight: $from to $to"
                    assertTrue(what, from >= 0f && to <= count)
                    assertTrue(what, index >= from && index + 1 <= to)
                    if (inSight > 3f) {
                        assertTrue("$what: a cut pill says that more follow", from % 1f == 0.5f || to % 1f == 0.5f)
                        assertTrue("$what: the neighbours are whole", index == 0 || index - 1 >= from)
                        assertTrue("$what: the neighbours are whole", index == count - 1 || index + 2 <= to)
                    }
                }
            }
        }
        assertEquals("all of them fit", 0f, pillsScrolledPast(2, count = 3, inSight = 3.5f), 0f)
    }

    @Test
    fun theSelectedTabKeepsItsNameOnlyWhereThereIsRoom() {
        assertTrue(dockShowsSelectedLabel(tabCount = 2, width = 249.dp, fontScale = 1f))
        assertFalse("three buttons beside two tabs on a narrow phone", dockShowsSelectedLabel(tabCount = 2, width = 149.dp, fontScale = 1f))
        assertFalse("large text needs more room", dockShowsSelectedLabel(tabCount = 3, width = 249.dp, fontScale = 2f))
        assertFalse("four tabs never", dockShowsSelectedLabel(tabCount = 4, width = 600.dp, fontScale = 1f))
    }

    @Test
    fun theHandleIsAlwaysLargeEnough() {
        fun room(
            navigationBar: Dp,
            tappable: Dp,
        ) = dockHandleRoom(navigationBar, tappable)
        assertEquals("gestures: half of it lies in the system's strip", DockHandleRoom(reserve = 24.dp, reach = 24.dp), room(24.dp, 0.dp))
        assertEquals("a thin strip leaves more to the app", DockHandleRoom(reserve = 32.dp, reach = 16.dp), room(16.dp, 0.dp))
        assertEquals("a high strip is not used up", DockHandleRoom(reserve = 24.dp, reach = 24.dp), room(40.dp, 0.dp))
        assertEquals("three buttons keep their taps", DockHandleRoom(reserve = 48.dp, reach = 0.dp), room(48.dp, 48.dp))
        assertEquals("no navigation bar at all", DockHandleRoom(reserve = 48.dp, reach = 0.dp), room(0.dp, 0.dp))
        for (bar in 0..60) {
            for (tappable in listOf(0.dp, bar.dp)) {
                val room = room(bar.dp, tappable)
                assertEquals(DOCK_TOUCH_SIZE, room.reserve + room.reach)
                assertTrue(room.reach <= bar.dp)
                assertTrue(room.reserve >= HANDLE_MIN_RESERVE)
            }
        }
    }
}
