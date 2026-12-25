package org.crux.ui.screen.home

import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * X's full-screen video viewer stays on the video that was opened, in both of X's clients, while
 * taps, seeking, zooming and closing stay X's own. The cases are in `live-web-x/viewer.js`.
 */
@RunWith(Parameterized::class)
class LiveWebXVideoViewerBehaviourTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = LiveWebXPages.run("viewer.js")
    }
}
