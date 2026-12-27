package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Test

class PostLimitsTest {
    @Test
    fun anyLinkCountsAs23() {
        assertEquals(23, weightedLength("https://example.org/a/very/long/path/that/goes/on/and/on?with=a&query=too"))
        assertEquals(4 + 23 + 1, weightedLength("See https://example.org/a."))
        assertEquals(5 + 23, weightedLength("From example.com"))
    }

    @Test
    fun quotesAndDashesCostOneAndOtherScriptsTwo() {
        assertEquals(7, weightedLength("“a – b”"))
        assertEquals(2, weightedLength("•"))
        assertEquals(4, weightedLength("日本"))
        assertEquals(4, weightedLength("cafe\u0301"))
    }

    @Test
    fun anEmojiCostsTwoHoweverItIsBuilt() {
        assertEquals(2, weightedLength("👍🏽"))
        assertEquals(2, weightedLength("👩‍👩‍👧"))
        assertEquals(2, weightedLength("🇮🇳"))
        assertEquals(2, weightedLength("1️⃣"))
        assertEquals(5, weightedLength("a👍 b"))
    }

    @Test
    fun copiedWordsAreATenthAndNeverMoreThan90() {
        assertEquals(25, PostLimits.copiedWords(120))
        assertEquals(30, PostLimits.copiedWords(300))
        assertEquals(90, PostLimits.copiedWords(5000))
        assertEquals(40, PostLimits.copiedWordsOfSocialPost(60))
    }

    @Test
    fun wordsAreCountedInScriptsWithoutSpacesToo() {
        assertEquals(4, wordCount("One, two – three four."))
        assertEquals(3, wordCount("古い橋が開"))
    }
}
