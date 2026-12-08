package org.crux.release

import java.io.File
import java.util.Properties
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The current version's changelog is shown by app stores (plain text, about 500 bytes at most) and
 * used as the GitHub release notes, so it must exist, stay short and carry no Markdown markup.
 */
class ChangelogRulesTest {
    private val root: File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "fdroid.properties").isFile }

    private fun currentChangelog(): File {
        val props = Properties().apply { File(root, "fdroid.properties").inputStream().use { load(it) } }
        val code = props.getProperty("versionCode").trim()
        return File(root, "fastlane/metadata/android/en-US/changelogs/$code.txt")
    }

    @Test
    fun theCurrentVersionHasAChangelog() {
        assertTrue("missing ${currentChangelog().path}", currentChangelog().isFile)
    }

    @Test
    fun theCurrentChangelogFitsStoreLimits() {
        val bytes = currentChangelog().readBytes()
        assertTrue("changelog is ${bytes.size} bytes, keep it at 500 or less", bytes.size <= 500)
    }

    @Test
    fun theCurrentChangelogIsPlainText() {
        val text = currentChangelog().readText()
        assertFalse("no Markdown bold", text.contains("**"))
        assertFalse("no Markdown headings", text.lines().any { it.startsWith("#") })
    }
}
