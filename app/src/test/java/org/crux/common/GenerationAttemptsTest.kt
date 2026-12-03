package org.crux.common

import org.junit.Assert.assertEquals
import org.junit.Test

class GenerationAttemptsTest {
    private val schema = StructuredFormat.Pattern("\\{\\}")

    @Test
    fun structuredRequestFallsBackToFreeTextThenToModelDefault() {
        assertEquals(
            listOf(
                GenerationAttempt(thinkingOff = true, format = schema),
                GenerationAttempt(thinkingOff = true, format = null),
                GenerationAttempt(thinkingOff = false, format = null),
            ),
            generationAttempts(thinkingOff = true, modelAlwaysThinkingOff = false, format = schema),
        )
    }

    @Test
    fun aModelThatAlwaysSkipsThinkingNeverRetriesWithThinkingOn() {
        assertEquals(
            listOf(
                GenerationAttempt(thinkingOff = true, format = schema),
                GenerationAttempt(thinkingOff = true, format = null),
            ),
            generationAttempts(thinkingOff = true, modelAlwaysThinkingOff = true, format = schema),
        )
    }

    @Test
    fun aPlainRequestWithThinkingAllowedIsOneAttempt() {
        assertEquals(
            listOf(GenerationAttempt(thinkingOff = false, format = null)),
            generationAttempts(thinkingOff = false, modelAlwaysThinkingOff = false, format = null),
        )
    }
}
