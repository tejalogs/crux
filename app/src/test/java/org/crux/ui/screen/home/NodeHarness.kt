package org.crux.ui.screen.home

import org.junit.Assume.assumeTrue
import java.util.concurrent.TimeUnit

/**
 * Finds node for the tests that run injected scripts against a fake page. On a developer machine
 * without node those tests skip; on CI (CI=true) a missing node fails them, so a broken runner
 * can never turn the whole behaviour suite green by skipping it.
 */
internal object NodeHarness {
    private val CANDIDATES = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node")
    private const val VERSION_TIMEOUT_SECONDS = 10L

    /** The first node command that runs, or null when there is none. */
    fun find(): String? = CANDIDATES.firstOrNull { canRun(it) }

    /** True when the environment says this is a CI run, where a missing tool is a failure. */
    fun isCi(env: Map<String, String> = System.getenv()): Boolean = env["CI"] == "true"

    /** A node command, or a skipped test (a failed one on CI) when node is not installed. */
    fun require(): String {
        val node = find()
        if (node == null) {
            check(!isCi()) { "node is not installed, and CI=true: the node-backed tests must run here" }
            assumeTrue("node is not installed", false)
        }
        return requireNotNull(node)
    }

    private fun canRun(command: String): Boolean =
        runCatching {
            val p = ProcessBuilder(command, "--version").redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor(VERSION_TIMEOUT_SECONDS, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)
}
