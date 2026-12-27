package org.crux.ui.screen.home

import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * What goes from the home feed and what always stays, where the feed ends, and that Instagram then
 * stops fetching. The cases are in `live-web-instagram/feed.js`.
 */
@RunWith(Parameterized::class)
class LiveWebInstagramFeedBehaviourTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = LiveWebInstagramPageCases.run("feed.js")
    }
}
