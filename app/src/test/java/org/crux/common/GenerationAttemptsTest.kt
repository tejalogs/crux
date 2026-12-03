package org.crux.common

import org.junit.Assert.assertEquals
import org.junit.Test

class GenerationAttemptsTest {
    private val schema = "{\"type\":\"object\"}"

    @Test
    fun structuredRequestFallsBackToFreeTextThenToModelDefault() {
        assertEquals(
            listOf(
                GenerationAttempt(thinkingOff = true, jsonSchema = schema),
                GenerationAttempt(thinkingOff = true, jsonSchema = null),
                GenerationAttempt(thinkingOff = false, jsonSchema = null),
            ),
            generationAttempts(thinkingOff = true, modelAlwaysThinkingOff = false, jsonSchema = schema),
        )
    }

    @Test
    fun aModelThatAlwaysSkipsThinkingNeverRetriesWithThinkingOn() {
        assertEquals(
            listOf(
                GenerationAttempt(thinkingOff = true, jsonSchema = schema),
                GenerationAttempt(thinkingOff = true, jsonSchema = null),
            ),
            generationAttempts(thinkingOff = true, modelAlwaysThinkingOff = true, jsonSchema = schema),
        )
    }

    @Test
    fun aPlainRequestWithThinkingAllowedIsOneAttempt() {
        assertEquals(
            listOf(GenerationAttempt(thinkingOff = false, jsonSchema = null)),
            generationAttempts(thinkingOff = false, modelAlwaysThinkingOff = false, jsonSchema = null),
        )
    }
}
