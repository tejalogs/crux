package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

/** What counts as typed text that must not get lost, on the shapes the sites' own fields have. */
class LiveWebTypedTextTest {
    /** Runs the check on a page at [address] with [fields], written as JavaScript objects. */
    private fun holdsText(
        address: String,
        vararg fields: String,
    ): String {
        val script =
            """
            var box = function(w, h) { return function() { return { width: w, height: h }; }; };
            var field = function(own) {
              return Object.assign({ tagName: 'INPUT', type: 'text', value: '', look: {}, getBoundingClientRect: box(300, 40) }, own);
            };
            var getComputedStyle = function(e) { return Object.assign({ visibility: 'visible', display: 'block' }, e.look); };
            var location = new URL('$address');
            var found = [${fields.joinToString { "field($it)" }}];
            var document = { activeElement: null, querySelectorAll: function() { return found; } };
            console.log(String($TYPED_TEXT_CHECK_JS));
            """.trimIndent()
        val process = ProcessBuilder(NodeHarness.require(), "-e", script).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        process.waitFor(20, TimeUnit.SECONDS)
        return output
    }

    @Test
    fun theSearchASiteRepeatsInItsOwnBoxIsNoDraft() {
        assertEquals("false", holdsText("https://x.com/search?q=pottery%20bowls&src=typed_query", "{ value: 'pottery bowls' }"))
        assertEquals("false", holdsText("https://www.reddit.com/search/?q=pottery+bowls", "{ type: 'search', value: ' pottery bowls ' }"))
        assertEquals("the person is writing another one", "true", holdsText("https://x.com/search?q=pottery", "{ value: 'pottery wheel' }"))
        assertEquals("true", holdsText("https://x.com/home", "{ value: 'pottery' }"))
    }

    @Test
    fun aReplyIsADraftOnASearchPageToo() {
        val search = "{ value: 'pottery' }"
        assertEquals("true", holdsText("https://x.com/search?q=pottery", search, "{ tagName: 'TEXTAREA', value: 'Lovely glaze' }"))
        assertEquals(
            "true",
            holdsText("https://x.com/search?q=pottery", search, "{ tagName: 'DIV', isContentEditable: true, innerText: 'Lovely glaze' }"),
        )
    }

    @Test
    fun fieldsNobodyCanSeeDoNotCount() {
        val filled = "value: 'from the site'"
        assertEquals("false", holdsText("https://www.linkedin.com/feed/", "{ $filled, getBoundingClientRect: box(0, 0) }"))
        assertEquals("false", holdsText("https://www.linkedin.com/feed/", "{ $filled, getBoundingClientRect: box(1, 1) }"))
        assertEquals("false", holdsText("https://www.linkedin.com/feed/", "{ $filled, look: { visibility: 'hidden' } }"))
        assertEquals("true", holdsText("https://www.linkedin.com/feed/", "{ $filled }"))
    }

    @Test
    fun aChosenFileCountsWhereverItsFieldIs() {
        assertEquals("true", holdsText("https://x.com/home", "{ type: 'file', files: [{}], getBoundingClientRect: box(0, 0) }"))
        assertEquals("false", holdsText("https://x.com/home", "{ type: 'file', files: [], getBoundingClientRect: box(0, 0) }"))
    }
}
