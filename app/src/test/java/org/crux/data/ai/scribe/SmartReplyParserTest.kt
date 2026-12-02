package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartReplyParserTest {
    @Test
    fun allFourTaggedRepliesComeBackInAngleOrder() {
        val raw =
            """
            [PUNCHY]: Three minute builds, finally.
            [INSIGHT]: Most of that is warm caches.
            [QUESTION]: Who gets paged when a runner dies?
            [COUNTERPOINT]: Someone now maintains runners.
            """.trimIndent()
        val options = requireNotNull(SmartReplyEngine.parseGemmaReplies(raw))
        assertEquals(SmartReplyAngle.entries, options.map { it.angle })
        assertEquals("Most of that is warm caches.", options.first().replyText)
    }

    @Test
    fun anAngleTheModelLeftOutIsNotInvented() {
        val raw = "**[INSIGHT]:** Most of that is warm caches.\n- QUESTION: Who gets paged at 2am?"
        val options = requireNotNull(SmartReplyEngine.parseGemmaReplies(raw))
        assertEquals(listOf(SmartReplyAngle.Insight, SmartReplyAngle.Question), options.map { it.angle })
    }

    @Test
    fun untaggedOutputBecomesOneInsightReply() {
        val options = requireNotNull(SmartReplyEngine.parseGemmaReplies("Honestly the caching is doing the heavy lifting here."))
        assertEquals(listOf(SmartReplyAngle.Insight), options.map { it.angle })
    }

    @Test
    fun blankOrUnusableOutputGivesNoReplies() {
        assertNull(SmartReplyEngine.parseGemmaReplies(""))
        assertNull(SmartReplyEngine.parseGemmaReplies("   \n  "))
        assertNull(SmartReplyEngine.parseGemmaReplies("ok"))
    }
}
