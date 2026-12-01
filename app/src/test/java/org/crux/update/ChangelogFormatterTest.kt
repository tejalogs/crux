package org.crux.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogFormatterTest {
    @Test
    fun parsesHeadingsBulletsBoldCodeAndLinks() {
        val raw =
            """
            ### New
            - **Daily Digest**: Ranks RSS posts locally with `TF-IDF`.
            - See [details](https://example.com/notes) for more.
            ### Fixes
            * Fixed X scroll jumps.
            Plain summary line.
            """.trimIndent()

        val blocks = parseChangelogBlocks(raw)
        assertEquals(6, blocks.size)
        assertEquals(ChangelogBlock.Section("New"), blocks[0])
        val firstBullet = blocks[1] as ChangelogBlock.Bullet
        assertEquals(
            listOf(
                ChangelogRun.Bold("Daily Digest"),
                ChangelogRun.Plain(": Ranks RSS posts locally with "),
                ChangelogRun.Code("TF-IDF"),
                ChangelogRun.Plain("."),
            ),
            firstBullet.runs,
        )
        val linkBullet = blocks[2] as ChangelogBlock.Bullet
        assertEquals(listOf(ChangelogRun.Plain("See details for more.")), linkBullet.runs)
        assertEquals(ChangelogBlock.Section("Fixes"), blocks[3])
        assertTrue(blocks[4] is ChangelogBlock.Bullet)
        assertEquals(ChangelogBlock.Paragraph(listOf(ChangelogRun.Plain("Plain summary line."))), blocks[5])
    }

    @Test
    fun plainTextStripsMarkdownSyntaxForNotifications() {
        val raw = "### Highlights\n- **X scroll**: Keeps `cellInnerDiv` steady.\n- Added [Dharma feeds](https://example.com)."
        assertEquals(
            "Highlights\n• X scroll: Keeps cellInnerDiv steady.\n• Added Dharma feeds.",
            changelogPlainText(raw),
        )
    }

    @Test
    fun stripsRawHtmlTagsAndHorizontalRules() {
        val raw =
            """
            <p align="center"><img src="icon.png" /></p>
            ---
            <h1>Crux</h1>
            - <strong>Clean</strong> update notes
            """.trimIndent()
        val blocks = parseChangelogBlocks(raw)
        assertEquals(2, blocks.size)
        assertEquals(ChangelogBlock.Paragraph(listOf(ChangelogRun.Plain("Crux"))), blocks[0])
        assertEquals(ChangelogBlock.Bullet(listOf(ChangelogRun.Plain("Clean update notes"))), blocks[1])
    }

    @Test
    fun formatsApkSizeLabelsCleanly() {
        assertNull(formatApkSizeLabel(0L))
        assertNull(formatApkSizeLabel(-5L))
        assertEquals("512 KB", formatApkSizeLabel(512L * 1024L))
        assertEquals("29.8 MB", formatApkSizeLabel((29.8 * 1024 * 1024).toLong()))
    }
}
