package org.crux.ui.screen.home

import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Which videos wait for a tap on Instagram, and which the person has already asked for. The cases are
 * in `live-web-instagram/tap.js`.
 */
@RunWith(Parameterized::class)
class LiveWebInstagramTapToPlayTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = LiveWebInstagramPageCases.run("tap.js")
    }
}
