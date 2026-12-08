package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs the real [pinchZoomViewportScript] under node against a tiny fake document. Skipped when
 * node is not installed.
 */
class LiveWebPinchZoomScriptTest {
    @Test
    fun lockedViewportIsOpenedUpAndOtherPartsStay() {
        val out = run("width=device-width,initial-scale=1,maximum-scale=1,user-scalable=0")
        assertEquals("width=device-width,initial-scale=1,maximum-scale=5,user-scalable=yes", out.lines()[0])
    }

    @Test
    fun spacedAndUppercaseEntriesAreReplacedToo() {
        val out = run("width=device-width, Maximum-Scale = 1.0, USER-SCALABLE=no")
        assertEquals("width=device-width,maximum-scale=5,user-scalable=yes", out.lines()[0])
    }

    @Test
    fun aSecondRunChangesNothing() {
        val out = run("width=device-width,maximum-scale=1")
        // Line 2 counts writes after the second run: it must be zero.
        assertEquals("0", out.lines()[1])
    }

    @Test
    fun pageWithNoViewportTagDoesNotThrow() {
        val out = run(null)
        assertEquals("ok", out.lines()[2])
    }

    private fun run(content: String?): String {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val attr = if (content == null) "null" else "'" + content + "'"
        val program =
            """
            var writes=0;
            var metas=$attr===null?[]:[{v:$attr,getAttribute:function(){return this.v},setAttribute:function(n,x){writes++;this.v=x}}];
            global.MutationObserver=function(){this.observe=function(){};this.disconnect=function(){}};
            global.document={head:{},documentElement:{},querySelectorAll:function(){return metas}};
            var src=${scriptAsJsString()};
            var status='ok';
            try{(0,eval)(src);}catch(e){status='threw '+e;}
            console.log(metas.length?metas[0].v:'none');
            var before=writes;
            try{(0,eval)(src);}catch(e){status='threw '+e;}
            console.log(writes-before);
            console.log(status);
            """.trimIndent()
        val dir = kotlin.io.path.createTempDirectory("pinchzoom").toFile()
        try {
            val file = File(dir, "harness.js").apply { writeText(program) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue("harness did not finish", process.waitFor(30, TimeUnit.SECONDS))
            assertEquals("harness failed:\n$output", 0, process.exitValue())
            return output.trim()
        } finally {
            dir.deleteRecursively()
        }
    }

    /** The script as a JS string literal, via JSON-style escaping. */
    private fun scriptAsJsString(): String =
        "\"" +
            pinchZoomViewportScript()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "") +
            "\""

    private fun canRun(command: String): Boolean =
        runCatching {
            val p = ProcessBuilder(command, "--version").redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)
}
