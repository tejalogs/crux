package org.crux.ui.component

import androidx.compose.ui.unit.dp
import org.crux.data.model.BottomBarStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/** The space screens under the scaffold leave for the bar (LocalBottomBarHeight). */
class BottomBarContentInsetTest {
    private val systemBar = 24.dp
    private val dock = 56.dp

    @Test
    fun aHiddenBarLeavesOnlyTheSystemBar() {
        BottomBarStyle.entries.forEach { style ->
            assertEquals(
                style.name,
                systemBar,
                bottomBarContentInset(showBottomBar = false, style = style, barHeight = dock, systemBarBottom = systemBar),
            )
        }
    }

    @Test
    fun theFloatingDockLeavesItsHeightAndItsMargin() {
        assertEquals(
            dock + 16.dp + systemBar,
            bottomBarContentInset(showBottomBar = true, style = BottomBarStyle.Floating, barHeight = dock, systemBarBottom = systemBar),
        )
    }

    @Test
    fun theClassicBarLeavesASmallerMargin() {
        assertEquals(
            dock + 8.dp + systemBar,
            bottomBarContentInset(showBottomBar = true, style = BottomBarStyle.Classic, barHeight = dock, systemBarBottom = systemBar),
        )
    }
}
