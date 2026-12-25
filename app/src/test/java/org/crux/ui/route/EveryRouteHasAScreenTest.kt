package org.crux.ui.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Opening a route that nobody draws ends the app, and the compiler does not notice. So the source is read. */
class EveryRouteHasAScreenTest {
    private val source = File("src/main/java/org/crux")

    private val declared: Set<String>
        get() {
            var group = ""
            return File(source, "ui/route/Route.kt").readLines().mapNotNullTo(mutableSetOf()) { line ->
                GROUP.find(line)?.let { group = it.groupValues[1] + "." }
                ROUTE.find(line)?.let { (if (it.groupValues[1].length == GROUP_INDENT) "" else group) + it.groupValues[2] }
            }
        }

    private val drawn: List<String>
        get() =
            source
                .walkTopDown()
                .filter { it.extension == "kt" }
                .flatMap { file -> ENTRY.findAll(file.readText()).map { it.groupValues[1] } }
                .toList()

    @Test
    fun everyRouteIsDrawnOnce() {
        assertTrue("the routes were not found", "Settings.Calm" in declared && "Home" in declared && declared.size > 40)
        assertEquals("routes without a screen", emptySet<String>(), declared - drawn.toSet())
        assertEquals("drawn twice", emptySet<String>(), drawn.groupingBy { it }.eachCount().filterValues { it > 1 }.keys)
    }

    private companion object {
        const val GROUP_INDENT = 4
        val GROUP = Regex("^ {4}sealed interface (\\w+)")
        val ROUTE = Regex("^( {4}| {8})data (?:object|class) (\\w+)")
        val ENTRY = Regex("entry<Route\\.([\\w.]+)>")
    }
}
