package org.crux.ui.screen.home

import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * What the page engine does with a list that puts another post into the same row ([ROW_MARKS_JS]):
 * when a row folds, when it is only blanked, when it comes back, what is counted, and what happens
 * when a switch no longer understands the site. The cases are in `live-web-x/marks.js`.
 */
@RunWith(Parameterized::class)
class LiveWebRowMarksBehaviourTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = LiveWebXPages.run("marks.js")
    }
}
