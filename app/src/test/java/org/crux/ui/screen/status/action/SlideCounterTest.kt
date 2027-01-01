package org.crux.ui.screen.status.action

import org.junit.Assert.assertEquals
import org.junit.Test

class SlideCounterTest {
    @Test
    fun numbersHaveAtLeastTwoDigits() {
        assertEquals("09", slideNumber(9))
        // The old "0${i}" format produced "012" here.
        assertEquals("12", slideNumber(12))
        assertEquals("100", slideNumber(100))
    }
}
