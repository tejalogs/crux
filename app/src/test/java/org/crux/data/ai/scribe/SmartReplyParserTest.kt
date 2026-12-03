package org.crux.data.ai.scribe

import org.crux.common.StructuredFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartReplyParserTest {
    @Test
    fun aPlainReplyIsReadForItsAngle() {
        val option = requireNotNull(SmartReplyEngine.parseReply("Who gets paged when a runner dies at 2am?", SmartReplyAngle.Question))
        assertEquals(SmartReplyAngle.Question, option.angle)
        assertEquals("Who gets paged when a runner dies at 2am?", option.replyText)
    }

    @Test
    fun labelsQuotesAndExtraLinesAreDropped() {
        val raw = "\n Reply: \"Warm caches did most of that, not the hardware.\"\nSecond line the model added."
        val option = requireNotNull(SmartReplyEngine.parseReply(raw, SmartReplyAngle.Insight))
        assertEquals("Warm caches did most of that, not the hardware.", option.replyText)
    }

    @Test
    fun emptyOrTinyAnswersAreNotReplies() {
        assertNull(SmartReplyEngine.parseReply(null, SmartReplyAngle.Punchy))
        assertNull(SmartReplyEngine.parseReply("   \n  ", SmartReplyAngle.Punchy))
        assertNull(SmartReplyEngine.parseReply("ok", SmartReplyAngle.Punchy))
    }

    @Test
    fun thePatternAcceptsOneCappedLine() {
        val insight = Regex(SmartReplyEngine.replyPattern(SmartReplyAngle.Insight))
        assertTrue(insight.matches("Warm caches did most of it."))
        assertTrue(insight.matches("x".repeat(280)))
        assertFalse(insight.matches("x".repeat(281)))
        assertFalse(insight.matches("two\nlines"))
        assertFalse(insight.matches(""))
        val punchy = Regex(SmartReplyEngine.replyPattern(SmartReplyAngle.Punchy))
        assertFalse(punchy.matches("x".repeat(91)))
    }

    @Test
    fun thePatternRejectsTheStrayOpenersSmallModelsWrite() {
        val pattern = Regex(SmartReplyEngine.replyPattern(SmartReplyAngle.Question))
        listOf(": Who?", ". Who?", " Who?", "{\"question\":\"Who?\"}", "- Who?", "#ci Who?").forEach {
            assertFalse(it, pattern.matches(it))
        }
        assertTrue(pattern.matches("¿Quién responde a las 2am?"))
        assertFalse("a question must end with ?", pattern.matches("Who gets paged"))
        assertTrue(pattern.matches("x".repeat(159) + "?"))
        assertFalse(pattern.matches("x".repeat(160) + "?"))
    }

    @Test
    fun theFormatAndBudgetFollowTheAngle() {
        SmartReplyAngle.entries.forEach { angle ->
            assertEquals(StructuredFormat.Pattern(SmartReplyEngine.replyPattern(angle)), SmartReplyEngine.replyFormat(angle))
            assertTrue(SmartReplyEngine.maxOutputTokens(angle) >= SmartReplyEngine.maxChars(angle) / 3)
        }
        assertTrue(SmartReplyEngine.maxOutputTokens(SmartReplyAngle.Punchy) < SmartReplyEngine.maxOutputTokens(SmartReplyAngle.Insight))
    }

    @Test
    fun thePromptIsOneShortTaskWithNoExampleToCopy() {
        val prompt =
            SmartReplyEngine.buildReplyPrompt(
                postText = "Moved CI to self-hosted runners.",
                angle = SmartReplyAngle.Question,
                tone = SmartReplyTone.Casual,
            )
        assertTrue(prompt.contains("replying to them"))
        assertTrue(prompt.contains("Ask one specific question"))
        assertTrue(prompt.contains(SmartReplyTone.Casual.promptDirective))
        assertTrue(prompt.startsWith("Someone posted this:"))
        assertTrue(prompt.contains("\"Moved CI to self-hosted runners.\""))
        assertTrue(prompt.contains("You are a different person replying"))
        assertFalse(prompt.contains("Example"))
        assertTrue("prompt too long: ${prompt.length}", prompt.length < 800)
    }
}
