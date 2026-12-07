package org.crux.ui.screen.home

import kotlin.test.Test
import kotlin.test.assertEquals

class ShareLeaveConfirmTest {
    @Test
    fun firstSiteWithTextAsksBeforeLeaving() {
        assertEquals(true, shareLeaveNeedsConfirm(0, "my post"))
    }

    @Test
    fun firstSiteWithoutTextLeavesAtOnce() {
        assertEquals(false, shareLeaveNeedsConfirm(0, ""))
        assertEquals(false, shareLeaveNeedsConfirm(0, "   "))
    }

    @Test
    fun laterSitesStepBackInsteadOfAsking() {
        assertEquals(false, shareLeaveNeedsConfirm(1, "my post"))
    }
}
