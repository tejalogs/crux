package org.crux.ui.screen.home

import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * What each of X's switches hides and leaves in X's newer web client, and that the older client's
 * pages are untouched by it. The cases are in `live-web-x/rules.js`.
 */
@RunWith(Parameterized::class)
class LiveWebXNextRulesTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = LiveWebXPages.run("rules.js")
    }
}
