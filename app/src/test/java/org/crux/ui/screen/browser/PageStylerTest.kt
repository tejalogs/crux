package org.crux.ui.screen.browser

import kotlin.system.measureTimeMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.crux.data.adblock.BlockerKind
import org.crux.data.adblock.BlockerStatus
import org.crux.data.adblock.PageBlocker
import org.crux.data.adblock.PageCosmetics
import org.crux.data.adblock.PageRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the lists' hiding reaches a page, and how often the page is looked at. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageStylerTest {
    private val story = "https://news.example.com/story"
    private val rules = PageCosmetics(css = ".ad{display:none}", script = "window.a=1", exceptions = setOf(".ok"), skipGeneral = false)

    private class FakePage : ScriptablePage {
        var now: List<String> = emptyList()
        var atStart: List<Pair<String, String>> = emptyList()
        var answer: String? = "[0,false,[],[]]"
        val looks: Int get() = now.count { it.startsWith("(function(key,last,stopped") }

        override fun run(
            script: String,
            onResult: (String?) -> Unit,
        ) {
            now = now + script
            if (script.startsWith("(function(key,last,stopped")) answer?.let(onResult)
        }

        override fun runAtStart(
            origin: String,
            script: String,
        ): (() -> Unit) {
            val entry = origin to script
            atStart = atStart + entry
            return { atStart = atStart - entry }
        }
    }

    private class FakeLists(
        var rules: PageCosmetics,
    ) : PageBlocker {
        var asked: List<Pair<Set<String>, Set<String>>> = emptyList()
        override val status = MutableStateFlow(BlockerStatus(BlockerKind.Brave))

        override fun blocks(request: PageRequest) = false

        override fun cosmetics(pageUrl: String) = rules

        override fun moreCss(
            classes: Collection<String>,
            ids: Collection<String>,
            exceptions: Set<String>,
        ): String {
            asked = asked + (classes.toSet() to ids.toSet())
            return if ("banner" in classes) ".banner{display:none}" else ""
        }
    }

    private class SlowLists(
        private val answersIn: Long,
        private val lists: PageBlocker,
    ) : PageBlocker by lists {
        override fun cosmetics(pageUrl: String): PageCosmetics {
            Thread.sleep(answersIn)
            return lists.cosmetics(pageUrl)
        }
    }

    private val page = FakePage()
    private val lists = FakeLists(rules)
    private var password: List<Boolean> = emptyList()

    private fun TestScope.styler(hides: (String) -> Boolean = { true }) =
        PageStyler(page, lists, hides, { listOf("https://ads.example/f") }, { password = password + it }, backgroundScope, StandardTestDispatcher(testScheduler))

    @Test
    fun theRulesAreInPlaceBeforeThePageStarts() =
        runTest {
            styler().prepare(story)
            runCurrent()
            assertEquals(
                listOf(
                    "https://news.example.com" to PageStyleScripts.addStyle(rules.css),
                    "https://news.example.com" to PageStyleScripts.runOnce(rules.script),
                ),
                page.atStart,
            )
        }

    @Test
    fun aPageAboutToStartHasItsRulesAtOnceUnlessTheListsAreSlow() =
        runTest {
            PageStyler(page, lists, { true }, { emptyList() }, {}, backgroundScope, Dispatchers.Unconfined).prepareAtOnce(story)
            assertEquals(2, page.atStart.size)
            page.atStart = emptyList()
            val slow = PageStyler(page, SlowLists(answersIn = 3_000, lists), { true }, { emptyList() }, {}, backgroundScope, Dispatchers.IO)
            val waited = measureTimeMillis { slow.prepareAtOnce(story) }
            assertTrue("the page was kept waiting for $waited ms", waited < 1_500)
            assertEquals(0, page.atStart.size)
        }

    @Test
    fun theSameRulesAreArrangedOnceAndNewOnesReplaceThem() =
        runTest {
            val styler = styler()
            styler.prepare(story)
            styler.prepare("https://news.example.com/other")
            runCurrent()
            assertEquals(2, page.atStart.size)
            lists.rules = rules.copy(css = ".new{display:none}", script = "")
            styler.prepare(story)
            runCurrent()
            assertEquals(listOf("https://news.example.com" to PageStyleScripts.addStyle(".new{display:none}")), page.atStart)
        }

    @Test
    fun onlyTheLastFewSitesAreKept() =
        runTest {
            val styler = styler()
            lists.rules = rules.copy(script = "")
            repeat(12) { styler.prepare("https://site$it.example/") }
            runCurrent()
            assertEquals((4..11).map { "https://site$it.example" }, page.atStart.map { it.first })
        }

    @Test
    fun aPageThatWasQuickerGetsItsRulesAsSoonAsItHasBegun() =
        runTest {
            styler().pageStarted(story)
            runCurrent()
            assertEquals(listOf(PageStyleScripts.addStyle(rules.css), PageStyleScripts.runOnce(rules.script)), page.now)
        }

    @Test
    fun namesOnThePageAreAskedAboutOnce() =
        runTest {
            val styler = styler()
            styler.pageStarted(story)
            page.answer = """[9,false,["banner","text"],["top"]]"""
            advanceTimeBy(1_100)
            page.answer = """[12,false,["banner","text","more"],["top"]]"""
            advanceTimeBy(1_300)
            assertEquals(listOf(setOf("banner", "text") to setOf("top"), setOf("more") to emptySet()), lists.asked)
            assertEquals(1, page.now.count { it == PageStyleScripts.addStyle(".banner{display:none}") })
            assertTrue("the next look says what was there before", page.now.last { it.startsWith("(function(key,last") }.contains(",9,"))
        }

    @Test
    fun aQuietPageIsLookedAtLessAndLessAndThenLeftAlone() =
        runTest {
            styler().pageStarted(story)
            advanceTimeBy(60_000)
            assertEquals(6, page.looks)
            advanceTimeBy(3_600_000)
            assertEquals(6, page.looks)
        }

    @Test
    fun scrollingBringsOneLookOnceItHasSettled() =
        runTest {
            val styler = styler()
            styler.pageStarted(story)
            advanceTimeBy(60_000)
            repeat(20) {
                styler.nudge()
                advanceTimeBy(100)
            }
            assertEquals("not while it moves", 6, page.looks)
            advanceTimeBy(500)
            assertEquals(7, page.looks)
            repeat(200) {
                styler.nudge()
                advanceTimeBy(1_000)
            }
            assertEquals("a page that never rests is not followed for ever", 60, page.looks)
        }

    @Test
    fun aNewPageEndsTheLooksAtTheOldOne() =
        runTest {
            val styler = styler()
            page.answer = """[9,true,["banner"],[]]"""
            styler.pageStarted(story)
            advanceTimeBy(1_100)
            styler.pageStarted("https://other.org/")
            assertEquals("the notice about a sign-in goes with its page", listOf(false, true, false), password)
            page.answer = """[3,false,["banner"],[]]"""
            advanceTimeBy(1_100)
            assertEquals("the new page's names are new again", 2, lists.asked.size)
        }

    @Test
    fun whereBlockingIsOffNothingTouchesThePage() =
        runTest {
            val styler = styler(hides = { false })
            styler.prepare(story)
            styler.pageStarted(story)
            styler.nudge()
            advanceTimeBy(60_000)
            assertEquals(emptyList<String>(), page.now)
            assertEquals(emptyList<Pair<String, String>>(), page.atStart)
        }

    @Test
    fun turningBlockingOffTakesTheArrangedRulesBack() =
        runTest {
            var hides = true
            val styler = styler(hides = { hides })
            styler.prepare(story)
            runCurrent()
            hides = false
            styler.prepare(story)
            runCurrent()
            assertEquals(emptyList<Pair<String, String>>(), page.atStart)
        }

    @Test
    fun aSiteTheListsAskNoGeneralHidingForIsStillLookedAtButNotAsked() =
        runTest {
            lists.rules = rules.copy(skipGeneral = true)
            page.answer = """[9,true,["banner"],[]]"""
            styler().pageStarted(story)
            advanceTimeBy(1_100)
            assertEquals(emptyList<Any>(), lists.asked)
            assertTrue(password.last())
        }

    @Test
    fun aPageThatNeverAnswersOrAnswersNonsenseIsLeftToItself() =
        runTest {
            page.answer = null
            styler().pageStarted(story)
            advanceTimeBy(120_000)
            assertEquals(6, page.looks)
            page.answer = "\"nonsense\""
            assertEquals(emptyList<Any>(), lists.asked)
        }

    @Test
    fun closingThePageStopsEverything() =
        runTest {
            val scope = TestScope(testScheduler)
            val styler = PageStyler(page, lists, { true }, { emptyList() }, {}, scope, StandardTestDispatcher(testScheduler))
            styler.pageStarted(story)
            advanceTimeBy(1_100)
            val before = page.now.size
            scope.cancel()
            styler.nudge()
            advanceTimeBy(60_000)
            assertEquals(before, page.now.size)
            assertFalse(page.now.isEmpty())
        }
}
