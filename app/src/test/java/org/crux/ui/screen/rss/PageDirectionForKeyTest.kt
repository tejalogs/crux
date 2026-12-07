package org.crux.ui.screen.rss

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageDirectionForKeyTest {
    @Test
    fun forwardKeys() {
        listOf(Key.PageDown, Key.Spacebar, Key.DirectionDown, Key.DirectionRight)
            .forEach { assertEquals(1, pageDirectionForKey(it)) }
    }

    @Test
    fun backwardKeys() {
        listOf(Key.PageUp, Key.DirectionUp, Key.DirectionLeft)
            .forEach { assertEquals(-1, pageDirectionForKey(it)) }
    }

    @Test
    fun shiftSpaceGoesBack() {
        assertEquals(-1, pageDirectionForKey(Key.Spacebar, shift = true))
        assertEquals(1, pageDirectionForKey(Key.PageDown, shift = true))
    }

    @Test
    fun otherKeysIgnored() {
        assertNull(pageDirectionForKey(Key.A))
        assertNull(pageDirectionForKey(Key.Back))
    }
}
