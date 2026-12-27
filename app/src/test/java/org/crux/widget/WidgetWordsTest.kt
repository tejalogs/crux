package org.crux.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A widget is seen many times a day, so its words stay calm: no counts, no hurry, no blame. */
class WidgetWordsTest {
    private val words =
        Regex("""<string name="(\w+)">(.*?)</string>""")
            .findAll(File("src/main/res/values/strings_ux_widget.xml").readText())
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()

    @Test
    fun `nothing shouts, counts or blames`() {
        assertTrue(words.isNotEmpty())
        val unwanted = listOf("!", "unread", "new stories", "%d", "\$d", "addict", "brain rot", "doomscroll", "wast", "don\\u2019t miss")
        val found = words.flatMap { (name, text) -> unwanted.filter { it in text.lowercase() }.map { "$name: $it" } }
        assertEquals(emptyList<String>(), found)
    }

    /** With the digest widget the feeds are fetched while Crux is closed, so no setting may deny that. */
    @Test
    fun `no setting says that Crux does nothing in the background`() {
        val texts = File("src/main/res/values").listFiles().orEmpty().filter { it.extension == "xml" }.map { it.readText() }
        assertTrue(texts.isNotEmpty())
        assertEquals(emptyList<String>(), texts.flatMap { Regex("(checks|does|fetches|loads) nothing in the background").findAll(it).map { found -> found.value } })
    }

    @Test
    fun `the lock says nothing about what is behind it`() {
        assertEquals("Crux is locked. Tap to open it.", words.toMap()["widget_digest_locked"])
    }
}
