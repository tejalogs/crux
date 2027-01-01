package org.crux.ui.screen.status.action

import androidx.compose.runtime.saveable.SaverScope
import org.crux.data.ai.scribe.KeyPoint
import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostKind
import org.crux.data.ai.scribe.PostLength
import org.crux.data.ai.scribe.PostQuote
import org.crux.data.ai.scribe.PostSource
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.SlideLayout
import org.crux.data.ai.scribe.SlideTemplate
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostDraftTest {
    private val first = KeyPoint("The harbour closed after the storm of 1962.")
    private val second = KeyPoint("The council bought it back for $2 million.")
    private val brief =
        PostBrief(
            source = PostSource("The quiet harbour", "", siteName = "Coast Letters", url = "https://coast.example/harbour"),
            points = listOf(first, second),
            mainPoint = first,
            quote = PostQuote("We waited until the lamps went out", "Ona Reis"),
        )
    private val fresh =
        SlideDeck(
            slides =
                listOf(
                    Slide(SlideLayout.Cover, "The quiet harbour", detail = "Coast Letters"),
                    Slide(SlideLayout.BigNumber, "“The council bought it back for \$2 million.”", figure = "\$2 million"),
                    Slide(SlideLayout.Source, "The quiet harbour", detail = "Coast Letters"),
                ),
            siteName = "Coast Letters",
        )

    private fun post(draft: PostDraft = PostDraft()) = PostInProgress(brief, draft)

    private fun PostDraft.edited() = post(this)

    @Test
    fun itStartsWithTheKindThatSuitsTheSourceBestAndNeedsNoTyping() {
        val post = post()
        assertEquals(PostKind.KeyPoints, post.kind)
        assertTrue(post.text.contains(first.sentence))
        assertTrue(post.text.endsWith(brief.source.url))
        assertFalse(post.draft.hasOwnWork)
    }

    @Test
    fun aKindTheSourceCannotFillFallsBackToOneItCan() {
        val teaser = brief.copy(points = emptyList(), mainPoint = null, quote = null)
        assertEquals(PostKind.OneIdea, PostInProgress(teaser, PostDraft(chosenKind = PostKind.Quote)).kind)
    }

    @Test
    fun everyKindAndLengthKeepsItsOwnChanges() {
        val short = post().withText("My short one")
        val long = short.copy(length = PostLength.Long).edited().withText("My long one")
        val quote = long.copy(chosenKind = PostKind.Quote)
        assertTrue(quote.edited().text.contains("Ona Reis"))
        val back = quote.copy(chosenKind = PostKind.KeyPoints)
        assertEquals("My long one", back.edited().text)
        assertEquals("My short one", back.copy(length = PostLength.Short).edited().text)
    }

    @Test
    fun typingTheSameTextAgainIsNoChange() {
        val written = post().text
        val changed = post().withText("$written!")
        assertTrue(changed.edited().isTextEdited)
        assertFalse(changed.edited().withText(written).edited().isTextEdited)
    }

    @Test
    fun undoingTheChangesBringsBackWhatCruxWrote() {
        val draft = post().withText("Something else").edited().withoutTextEdits()
        assertEquals(post().text, draft.edited().text)
    }

    @Test
    fun ownWordsGoFirst() {
        val draft = post().withOwnView("I grew up there.")
        assertTrue(draft.edited().text.startsWith("I grew up there.\n\n"))
        assertTrue(draft.hasOwnWork)
    }

    @Test
    fun ownWordsGoFirstInAnEditedPostToo() {
        val edited = post().withText("Edited by hand")
        val typing = edited.edited().withOwnView("Yes").edited().withOwnView("Yes, it")
        assertEquals("Yes, it\n\nEdited by hand", typing.edited().text)
        assertEquals("Edited by hand", typing.edited().withOwnView("").edited().text)
    }

    @Test
    fun ownWordsAreNotAddedTwiceWhenTheStartWasChangedByHand() {
        val draft = post().withOwnView("I agree.")
        val changed = draft.edited().withText("I do agree.\n\nThe rest").edited().withOwnView("I agree. Mostly.")
        assertEquals("I do agree.\n\nThe rest", changed.edited().text)
        assertTrue(changed.edited().isOwnViewLeftOut)
        assertFalse(draft.edited().isOwnViewLeftOut)
    }

    @Test
    fun theHeadlineIsTheTitleUnlessTheyWroteTheFirstLine() {
        assertEquals("The quiet harbour", post().headline)
        assertEquals("", post().withOwnView("I grew up there.").edited().headline)
        assertEquals("", post().withText("My harbour").edited().headline)
        assertEquals("a change further down is no headline", "The quiet harbour", post().withText(post().text + "\nMine").edited().headline)
        val social = brief.copy(source = brief.source.copy(title = "", author = "Rosa Keller"))
        assertEquals("“${first.sentence}”", PostInProgress(social, PostDraft()).headline)
    }

    @Test
    fun aPastedBookIsCutSoThatItCanBeSaved() {
        assertEquals(MOST_TYPED, post().withText("a".repeat(MOST_TYPED * 3)).edited().text.length)
    }

    @Test
    fun shorterLinesAreShownButNeverOverTheirOwnText() {
        val lines = mapOf(second.sentence to "The council paid $2 million for it.")
        val untouched = PostDraft(shorterLines = lines)
        assertTrue(untouched.edited().text.contains("The council paid $2 million for it."))
        val edited = post().withText("Mine").copy(shorterLines = lines)
        assertEquals("Mine", edited.edited().text)
        assertEquals(lines, untouched.edited().brief.shorterLines())
    }

    // --- Slides ---

    private fun PostDraft.slides() = edited().deck(fresh, byline = " Tess ").slides

    @Test
    fun untouchedSlidesFollowTheChosenLookAndName() {
        val deck = post(PostDraft(template = SlideTemplate.Night)).deck(fresh, byline = " Tess ")
        assertEquals(fresh.copy(template = SlideTemplate.Night, byline = "Tess"), deck)
    }

    @Test
    fun theLargeNumberFollowsTheSentence() {
        val draft = post().withSlideText(fresh, 1, "“The council bought it back for \$3.5 million.”")
        assertEquals("\$3.5 million", draft.slides()[1].figure)
    }

    @Test
    fun aNumberSlideWithoutANumberIsPlainUntilOneIsTypedAgain() {
        val without = post().withSlideText(fresh, 1, "The council bought it back.")
        assertEquals(Slide(SlideLayout.Statement, "The council bought it back."), without.slides()[1])
        val again = without.edited().withSlideText(fresh, 1, "The council bought it back for \$4 million.")
        assertEquals(SlideLayout.BigNumber, again.slides()[1].layout)
        assertEquals("\$4 million", again.slides()[1].figure)
    }

    @Test
    fun changedSlidesStayWhenTextLookOrLinesChange() {
        val draft = post().withSlideDetail(fresh, 0, "My own list")
        val later = draft.edited().withText("New text").copy(template = SlideTemplate.Clay, shorterLines = mapOf(second.sentence to "Short."))
        assertEquals("My own list", later.slides()[0].detail)
    }

    @Test
    fun eachKindHasItsOwnSlides() {
        val draft = post().withoutSlide(fresh, 1)
        assertEquals(2, draft.slides().size)
        assertEquals(3, draft.copy(chosenKind = PostKind.Quote).slides().size)
        assertEquals(fresh.slides, draft.edited().withoutSlideEdits().slides())
    }

    @Test
    fun aFullSlideIsSharedOutInItsPlace() {
        val parts = listOf(Slide(SlideLayout.Statement, "One."), Slide(SlideLayout.Statement, "Two."))
        val slides = post().withSlideSharedOut(fresh, 1, parts).slides()
        assertEquals(listOf(fresh.slides[0]) + parts + fresh.slides[2], slides)
    }

    @Test
    fun aChangeCanBeTakenBackOnlyRightAfterIt() {
        val after = post().withoutSlide(fresh, 1)
        val change = UndoneChange(before = PostDraft(), after = after)
        assertTrue(change.canBeTakenBack(after))
        assertFalse(change.canBeTakenBack(after.copy(ownView = "Something new")))
    }

    // --- Saving ---

    private fun save(draft: PostDraft): String = with(PostDraftSaver) { SaverScope { true }.save(draft) }!!

    @Test
    fun everythingChosenAndTypedComesBack() {
        val draft =
            post()
                .withText("Edited \"by\" hand\n\nनमस्ते")
                .edited()
                .withSlideText(fresh, 1, "“No number.”")
                .copy(
                    chosenKind = PostKind.KeyPoints,
                    ownView = "Yes",
                    template = SlideTemplate.Fog,
                    shorterLines = mapOf("a" to "b"),
                    withPictures = false,
                    sites = setOf(LiveWebSite.LinkedIn),
                )
        assertEquals(draft, PostDraftSaver.restore(save(draft)))
    }

    @Test
    fun theArticleIsNotSaved() {
        assertFalse(save(post().withOwnView("Yes")).contains("harbour"))
    }

    @Test
    fun aDraftThatCannotBeReadStartsAfresh() {
        assertNull(PostDraftSaver.restore("not a draft"))
        assertNull(PostDraftSaver.restore("""{"length":"Gigantic"}"""))
    }

    @Test
    fun lengthsAreCountedForThePlaceTheyAreMeantFor() {
        val link = "https://coast.example/" + "a".repeat(300)
        assertEquals(PostCount(23, 280), postCount(link, PostLength.Short))
        assertEquals(PostCount(link.length, 3000), postCount(link, PostLength.Long))
        assertTrue(postCount("a".repeat(281), PostLength.Short).isTooLong)
    }
}
