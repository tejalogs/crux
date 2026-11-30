package org.crux.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

/** The kept dock slides away in a hidden state, but the bar inside keeps drawing its shown look. */
class BottomBarShownLookTest {
    @Test
    fun aHiddenStateDrawsAsItsShownState() {
        assertEquals(BottomBarState.FloatingNormal, BottomBarState.FloatingHidden.shownLook())
        assertEquals(BottomBarState.ClassicNormal, BottomBarState.ClassicHidden.shownLook())
    }

    @Test
    fun shownStatesAreLeftAsTheyAre() {
        listOf(BottomBarState.FloatingNormal, BottomBarState.FloatingMinimized, BottomBarState.ClassicNormal).forEach {
            assertEquals(it, it.shownLook())
        }
    }

    @Test
    fun noStateMapsToAHiddenOne() {
        BottomBarState.entries.forEach {
            val look = it.shownLook()
            assert(look != BottomBarState.FloatingHidden && look != BottomBarState.ClassicHidden) { "$it -> $look" }
        }
    }
}
