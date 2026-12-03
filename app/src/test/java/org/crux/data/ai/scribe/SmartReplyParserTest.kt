package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun aConstrainedJsonAnswerGivesAllFourReplies() {
        val raw =
            "{\"insight\":\"Most of that is warm caches.\",\"question\":\"Who gets paged at 2am?\"," +
                "\"counterpoint\":\"Someone now maintains runners.\",\"punchy\":\"Three minute builds, finally.\"}"
        val options = requireNotNull(SmartReplyEngine.parseGemmaReplies(raw))
        assertEquals(SmartReplyAngle.entries, options.map { it.angle })
        assertEquals("Who gets paged at 2am?", options[1].replyText)
    }

    @Test
    fun jsonInsideACodeFenceOrSentenceIsStillRead() {
        val raw = "Sure, here you go:\n```json\n{\"question\": \"Who gets paged at 2am?\", \"punchy\": \"Finally.\"}\n```"
        val options = requireNotNull(SmartReplyEngine.parseGemmaReplies(raw))
        assertEquals(listOf(SmartReplyAngle.Question, SmartReplyAngle.Punchy), options.map { it.angle })
    }

    @Test
    fun emptyJsonValuesAreNotReplies() {
        assertNull(SmartReplyEngine.parseGemmaReplies("{\"insight\": \"\", \"question\": \"  \"}"))
    }

    @Test
    fun brokenJsonFallsBackToTaggedLines() {
        val raw = "{ not json\n[INSIGHT]: Most of that is warm caches."
        val options = requireNotNull(SmartReplyEngine.parseGemmaReplies(raw))
        assertEquals(listOf(SmartReplyAngle.Insight), options.map { it.angle })
    }

    @Test
    fun theSchemaRequiresExactlyTheFourAngles() {
        val schema = Json.parseToJsonElement(SmartReplyEngine.REPLIES_JSON_SCHEMA).jsonObject
        val required = schema.getValue("required").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("insight", "question", "counterpoint", "punchy"), required)
        assertEquals(required.toSet(), schema.getValue("properties").jsonObject.keys)
        assertEquals("false", schema.getValue("additionalProperties").jsonPrimitive.content)
    }

    @Test
    fun thePromptAsksForTheSameJsonKeys() {
        val prompt = SmartReplyEngine.buildGemmaPrompt(postText = "Moved CI to self-hosted runners.")
        assertTrue(prompt.contains("OUTPUT FORMAT: one JSON object with the keys insight, question, counterpoint and punchy"))
    }
}
