package org.crux.ui.screen.crux

import kotlin.test.Test
import kotlin.test.assertEquals

class XWeightedLengthTest {
    @Test
    fun plainAsciiCountsOnePerCharacter() {
        assertEquals(5, xWeightedLength("hello"))
        assertEquals(0, xWeightedLength(""))
    }

    @Test
    fun urlsCountTwentyThreeWhateverTheirLength() {
        assertEquals(23, xWeightedLength("https://example.com/a/very/long/path?with=query&and=more"))
        assertEquals(4 + 23, xWeightedLength("see https://a.co"))
        assertEquals(23 + 1 + 23, xWeightedLength("https://a.co www.example.org"))
    }

    @Test
    fun cjkCountsTwoPerCharacter() {
        assertEquals(6, xWeightedLength("你好吗"))
        assertEquals(2 + 1, xWeightedLength("你a"))
    }

    @Test
    fun emojiCountsTwo() {
        assertEquals(2, xWeightedLength("😀"))
        assertEquals(1 + 2, xWeightedLength("a😀"))
    }

    @Test
    fun joinedEmojiCountOnce() {
        // family: man ZWJ woman ZWJ girl
        assertEquals(2, xWeightedLength("👨‍👩‍👧"))
        // thumbs up with skin tone modifier
        assertEquals(2, xWeightedLength("👍🏽"))
    }

    @Test
    fun accentedLatinAndCommonPunctuationCountOne() {
        assertEquals(4, xWeightedLength("café"))
        assertEquals(3, xWeightedLength("‘a’"))
    }

    @Test
    fun postLengthAddsTheSeparateLinkAsTwentyFourWhenSet() {
        assertEquals(5, xPostLength("hello", ""))
        assertEquals(5, xPostLength("hello", "  "))
        assertEquals(5 + 24, xPostLength("hello", "https://example.com/long/path"))
    }

    @Test
    fun bareDomainsCountAsLinks() {
        assertEquals(5 + 23, xWeightedLength("read example.com"))
        assertEquals(23, xWeightedLength("example.com/some/long/path?x=1"))
        assertEquals(23, xWeightedLength("blog.example.co.uk"))
    }

    @Test
    fun plainDotsAndEmailAddressesAreNotLinks() {
        assertEquals(11, xWeightedLength("wait. what?"))
        assertEquals(4, xWeightedLength("e.g."))
        assertEquals(16, xWeightedLength("me@example.com x"))
    }

    @Test
    fun trailingPunctuationIsNotPartOfTheLink() {
        assertEquals(23 + 1, xWeightedLength("https://a.co."))
        assertEquals(23 + 2, xWeightedLength("https://a.co/x),"))
        assertEquals(1 + 23 + 1, xWeightedLength("(https://a.co/x)"))
        assertEquals(23 + 3, xWeightedLength("example.com?!."))
        // Opening quote 1 + link 23 + closing quote 1.
        assertEquals(1 + 23 + 1, xWeightedLength("\"https://a.co/x\""))
    }

    @Test
    fun flagPairCountsOnce() {
        assertEquals(2, xWeightedLength("\uD83C\uDDEC\uD83C\uDDE7"))
        assertEquals(4, xWeightedLength("\uD83C\uDDEC\uD83C\uDDE7\uD83C\uDDEB\uD83C\uDDF7"))
        assertEquals(1 + 2, xWeightedLength("a\uD83C\uDDEC\uD83C\uDDE7"))
    }

    @Test
    fun keycapCountsOnce() {
        assertEquals(2, xWeightedLength("1\uFE0F\u20E3"))
        assertEquals(2, xWeightedLength("1\u20E3"))
    }

    @Test
    fun unsavedChangesNeedTextThatDiffersFromTheStart() {
        assertEquals(false, composeHasUnsavedChanges("", "", ""))
        assertEquals(false, composeHasUnsavedChanges("Post this", "Post this", ""))
        assertEquals(true, composeHasUnsavedChanges("Post this!", "Post this", ""))
        assertEquals(true, composeHasUnsavedChanges("hello", "", ""))
        assertEquals(false, composeHasUnsavedChanges("   ", "", ""))
        assertEquals(true, composeHasUnsavedChanges("", "", "https://a.co"))
        assertEquals(true, composeHasUnsavedChanges("Post this", "Post this", "https://a.co"))
    }
}
