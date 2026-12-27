package org.crux.ui.screen.home

import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * An opened Reel plays and can be tapped, and no swipe leads to another one, wherever its player
 * lies; everything else on Instagram scrolls as before. The cases are in `live-web-instagram/reels.js`.
 */
@RunWith(Parameterized::class)
class LiveWebInstagramReelsBehaviourTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = LiveWebInstagramPageCases.run("reels.js")
    }
}
