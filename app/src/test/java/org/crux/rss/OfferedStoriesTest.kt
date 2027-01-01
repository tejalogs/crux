package org.crux.rss

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class OfferedStoriesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `a day counts once and today does not count yet`() {
        val days = emptyMap<String, List<Long>>().withShown(listOf("a", "b"), 20261230L).withShown(listOf("a"), 20261230L).withShown(listOf("a"), 20270102L)
        assertEquals(mapOf("a" to 1, "b" to 1), days.timesBefore(20270102L))
        assertEquals(mapOf("a" to 2, "b" to 1), days.timesBefore(20270103L))
        assertEquals(setOf("a"), days.shownOn(20270102L))
    }

    @Test
    fun `a story is forgotten only after it can no longer be offered`() {
        val days = mapOf("old" to listOf(20261201L), "both" to listOf(20261201L, 20270101L))
        assertEquals("three weeks later it still counts", 1, days.timesBefore(20261222L)["old"])
        assertEquals(mapOf("both" to 1), days.timesBefore(20270103L))
        assertEquals(mapOf("both" to listOf(20270101L), "new" to listOf(20270103L)), days.withShown(listOf("new"), 20270103L))
    }

    @Test
    fun `it is kept on the phone and a damaged note starts anew`() {
        OfferedStories(context).remember(listOf("a"), 20261227L)
        assertEquals(mapOf("a" to listOf(20261227L)), OfferedStories(context).load())
        context.getSharedPreferences(DIGEST_PREFERENCES, Context.MODE_PRIVATE).edit().putString("offered", "{broken").commit()
        assertTrue(OfferedStories(context).load().isEmpty())
    }
}
