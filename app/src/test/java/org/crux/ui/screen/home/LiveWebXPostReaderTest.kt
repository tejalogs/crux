package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which post Save post and Smart Reply take on X, and what they read. The cases are in `live-web-x/posts.js`. */
class LiveWebXPostReaderTest {
    @Test
    fun bothScriptsReadThePostsOfBothClients() {
        val problems = LiveWebXPages.run("posts.js").filter { (_, problem) -> problem != null }
        assertEquals("", problems.joinToString("\n") { (name, problem) -> "$name: $problem" })
    }

    @Test
    fun anOldWebViewCanReadThemToo() {
        listOf(EXTRACT_BOOKMARK_POST_SCRIPT, READ_POST_SCRIPT).forEach { assertTrue(it.contains("var xNextParts=function(el){")) }
        listOf(":has(", "=>", "`", "let ", "const ", "?.").forEach { assertFalse(it, X_NEXT_POST_READER_JS.contains(it)) }
    }

    @Test
    fun itNeverTouchesThePage() {
        val acts = listOf(".click(", ".focus(", "scroll", "setAttribute", "innerHTML", "fetch(", "XMLHttpRequest", ".value=", ".submit(", "localStorage")
        acts.forEach { assertFalse(it, X_NEXT_POST_READER_JS.contains(it)) }
        assertFalse(X_NEXT_POST_READER_JS.contains(Regex("crux|cx", RegexOption.IGNORE_CASE)))
    }
}
