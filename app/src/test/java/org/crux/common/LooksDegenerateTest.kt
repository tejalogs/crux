package org.crux.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LooksDegenerateTest {
    @Test
    fun gpuGarbageIsCaught() {
        assertTrue(looksDegenerate("!".repeat(320)))
        assertTrue(looksDegenerate("00" + "5".repeat(300)))
        assertTrue(looksDegenerate("The answer is " + "a".repeat(20)))
    }

    @Test
    fun realRepliesPass() {
        assertFalse(looksDegenerate("Who gets paged when a runner dies at 2am?"))
        assertFalse(looksDegenerate("Wow!!!"))
        assertFalse(looksDegenerate(""))
        assertFalse(looksDegenerate("3 minute builds would change my whole day."))
    }
}
