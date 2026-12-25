package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** The unread counts on X's own bar, in both of its clients. The cases are in `live-web-x/unread.js`. */
class LiveWebXUnreadTest {
    @Test
    fun theBarsOfBothClientsAreRead() {
        val problems = LiveWebXPages.run("unread.js").filter { (_, problem) -> problem != null }
        assertEquals("", problems.joinToString("\n") { (name, problem) -> "$name: $problem" })
    }
}
