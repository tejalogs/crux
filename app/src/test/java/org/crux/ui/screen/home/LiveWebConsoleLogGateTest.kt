package org.crux.ui.screen.home

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WebView copies a page's console lines into logcat when onConsoleMessage returns false, and those
 * lines can hold personal data. Every call to the default implementation must be debug-only.
 */
class LiveWebConsoleLogGateTest {
    private val root: File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "fdroid.properties").isFile }

    private val sources: List<File> =
        File(root, "app/src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun defaultConsoleLoggingIsDebugOnly() {
        val offenders =
            sources.flatMap { file ->
                file.readLines().withIndex()
                    .filter { (_, line) -> "super.onConsoleMessage(" in line && "BuildConfig.DEBUG" !in line }
                    .map { (i, _) -> "${file.name}:${i + 1}" }
            }
        assertTrue("ungated super.onConsoleMessage: $offenders", offenders.isEmpty())
    }

    @Test
    fun hardenedBrowserClientOverridesConsoleMessage() {
        val file = sources.first { it.name == "LockAwareWebChromeClient.kt" }
        val text = file.readText()
        val body = text.substringAfter("class LockAwareWebChromeClient").substringBefore("\n}\n")
        assertTrue(body.contains("override fun onConsoleMessage("))
    }
}
