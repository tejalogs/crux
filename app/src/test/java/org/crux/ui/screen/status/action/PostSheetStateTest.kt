package org.crux.ui.screen.status.action

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.crux.data.ai.scribe.KeyPoint
import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostKind
import org.crux.data.ai.scribe.PostTestArticles
import org.crux.data.ai.scribe.SlideLayout
import org.crux.data.ai.scribe.SlideTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostSheetStateTest {
    private val preferences get() = PostPreferences(RuntimeEnvironment.getApplication() as Context)
    private val drafts get() = PostDraftStore(RuntimeEnvironment.getApplication() as Context)
    private var recorded = emptyList<String>()

    private fun state(
        request: PostRequest = PostRequest(PostTestArticles.river, feedLink = "https://feed.example/1"),
        record: suspend (String) -> Unit = { recorded = recorded + it },
    ) = PostSheetState(request, mutableStateOf(PostDraft()), mutableStateOf(""), preferences, drafts, record, worker = Dispatchers.Unconfined)

    private suspend fun ready(state: PostSheetState = state()) =
        state.apply {
            readSource()
            makeSlides()
            measureSlides()
        }

    private fun KeyPoint.shorter() = copy(shown = "Shorter.")

    @Test
    fun postAndSlidesAreThereWithoutAnyTyping() =
        runTest {
            val state = ready()
            assertTrue(state.post!!.text.contains("salmon"))
            assertTrue(state.deck!!.saysSomething(isArticle = true))
            assertEquals(SlideLayout.Source, state.deck!!.slides.last().layout)
            assertTrue(state.overfull.isEmpty())
        }

    @Test
    fun theirWorkIsThereAgainAfterAndroidClosedCrux() =
        runTest {
            val before = ready()
            before.change(before.post!!.withOwnView("I grew up there."))
            assertTrue(!before.showsEarlierWork)
            before.keepWork()
            drafts.keep(PostTestArticles.river, before.draft).join()
            val other = ready(state(PostRequest(PostTestArticles.socialPost)))
            assertFalse("only with the article it belongs to", other.draft.hasOwnWork)
            other.close()
            val after = ready()
            assertEquals(before.draft, after.draft)
            assertTrue(after.showsEarlierWork)
            after.change(after.draft.copy(ownView = "Mine"))
            assertFalse(after.showsEarlierWork)
        }

    @Test
    fun closingOnPurposeKeepsNothing() =
        runTest {
            val state = ready()
            state.change(state.post!!.withOwnView("I grew up there."))
            state.keepWork()
            state.close()
            state.keepWork()
            drafts.forget(PostTestArticles.socialPost).join()
            assertFalse(ready().draft.hasOwnWork)
        }

    @Test
    fun aKeptDraftThatCannotBeReadStartsAfresh() =
        runTest {
            val file = File(RuntimeEnvironment.getApplication().noBackupFilesDir, "post_draft.json")
            file.writeText("{ half of")
            assertFalse(ready().draft.hasOwnWork)
        }

    @Test
    fun aTitleAloneGivesNoSlides() =
        runTest {
            val source = PostTestArticles.river.copy(text = "", html = null)
            val state = ready(state(PostRequest(source)))
            assertEquals(listOf(PostKind.OneIdea), state.post!!.brief.kinds)
            assertFalse(state.freshDeck!!.saysSomething(isArticle = true))
        }

    @Test
    fun slidesFromASocialPostDoNotSpeakOfAnArticle() =
        runTest {
            val state = ready(state(PostRequest(PostTestArticles.socialPost)))
            val slides = state.deck!!.slides
            assertTrue(slides.none { it.layout == SlideLayout.Source })
            assertEquals("Rosa Keller" to "Mastodon", slides.last().text to slides.last().detail)
        }

    @Test
    fun aSlideThatWasFilledTooFullCanBeSharedOut() =
        runTest {
            val state = ready()
            val index = state.deck!!.slides.indexOfFirst { it.layout == SlideLayout.Statement }
            val sentence = "The old boats lay on the sand behind the harbour wall all winter long. "
            state.change(state.post!!.withSlideText(state.freshDeck!!, index, sentence.repeat(9).trim()))
            state.measureSlides()
            val parts = state.overfull.getValue(index)
            assertTrue(parts.size > 1)
            state.change(state.post!!.withSlideSharedOut(state.freshDeck!!, index, parts))
            state.measureSlides()
            assertTrue(state.overfull.isEmpty())
        }

    @Test
    fun oneEndlessSentenceIsReportedButCannotBeSharedOut() =
        runTest {
            val state = ready()
            state.change(state.post!!.withSlideText(state.freshDeck!!, 1, "and then the tide " .repeat(60).trim()))
            state.measureSlides()
            assertEquals(mapOf(1 to emptyList<Any>()), state.overfull)
        }

    @Test
    fun shorteningSaysHowManyLinesChangedAndCanBeTakenBack() =
        runTest {
            val state = ready()
            val before = state.post!!.text
            state.shorten { it.copy(points = it.points.map { point -> point.shorter() }) }
            assertEquals(Shortening.Done(state.post!!.brief.points.size), state.shortening)
            assertTrue(state.post!!.text.contains("Shorter."))
            state.useOriginalLines()
            assertEquals(before, state.post!!.text)
            assertEquals(Shortening.Idle, state.shortening)
        }

    @Test
    fun shorteningNeverReplacesWhatThePersonWrote() =
        runTest {
            val state = ready()
            state.change(state.post!!.withText("My own post"))
            state.shorten { it.copy(points = it.points.map { point -> point.shorter() }) }
            assertEquals("My own post", state.post!!.text)
        }

    @Test
    fun whenNoLinePassesNothingChanges() =
        runTest {
            val state = ready()
            val before = state.draft
            state.shorten { null }
            assertEquals(Shortening.NothingChanged, state.shortening)
            assertEquals(before, state.draft)
        }

    @Test
    fun shorteningCanBeStoppedAndRunsOnce() =
        runTest {
            val state = ready()
            var runs = 0
            val slow: suspend (PostBrief) -> PostBrief? = {
                runs++
                CompletableDeferred<PostBrief?>().await()
            }
            val job = launch { state.shorten(slow) }
            yield()
            assertEquals(Shortening.Running, state.shortening)
            state.shorten(slow)
            job.cancel()
            job.join()
            assertEquals(Shortening.Idle, state.shortening)
            assertEquals(1, runs)
        }

    @Test
    fun theDigestHearsOnceThatAStoryWasUsed() =
        runTest {
            val state = ready()
            repeat(2) { state.recordUse() }
            assertEquals(listOf("https://feed.example/1"), recorded)
            ready(state(PostRequest(PostTestArticles.socialPost))).recordUse()
            assertEquals(1, recorded.size)
        }

    @Test
    fun aFailureToRecordDoesNotStopThePost() = runTest { ready(state(record = { error("no database") })).recordUse() }

    @Test
    fun theLookAndTheNameAreRemembered() {
        val state = state()
        state.choose(SlideTemplate.Clay)
        state.nameOnSlides("Tess Vale")
        assertEquals(SlideTemplate.Clay, preferences.template)
        assertEquals("Tess Vale", preferences.byline)
        state.nameOnSlides(" ")
        assertEquals("", preferences.byline)
    }

    @Test
    fun oneTaskRunsAtATimeAndAFailureIsSaid() =
        runTest {
            var failures = 0
            var runs = 0
            val tasks = PostTasks(this, onFailure = { failures++ })
            repeat(3) { tasks.start(PostTask.Share) { runs++; error("disk") } }
            testScheduler.advanceUntilIdle()
            assertEquals(1 to 1, runs to failures)
            tasks.start(PostTask.OpenSites) { true }
            testScheduler.advanceUntilIdle()
            assertEquals("nothing runs twice while a site opens", PostTask.OpenSites, tasks.running)
        }
}
