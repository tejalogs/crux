package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideDesignerTest {
    private val source =
        PostSource(
            title = "Why the harbour went quiet",
            text = "",
            author = "Mira Holt",
            siteName = "Coast Letters",
            url = "https://www.example.org/harbour",
        )
    private val nets = KeyPoint("Most of the nets were sold before winter.")
    private val cost = KeyPoint("The repair cost $2.5 billion.")
    private val ferry = KeyPoint("The ferry carries up to 40% fewer cars.")
    private val school = KeyPoint("The school kept 60% of its pupils.")
    private val said = KeyPoint("“We waited for the boats until the lamps went out,” said Ona Reis.")
    private val quote = PostQuote("We waited for the boats until the lamps went out,", "Ona Reis")

    private fun brief(
        vararg points: KeyPoint,
        main: KeyPoint? = points.firstOrNull(),
        quote: PostQuote? = null,
        source: PostSource = this.source,
    ) = PostBrief(source, points.toList(), main, quote)

    private fun SlideDeck.layouts() = slides.map { it.layout }

    @Test
    fun aDeckOpensWithTheTitleAndEndsWithTheSource() {
        val deck = SlideDesigner.deck(brief(nets, cost), byline = " @reader ")
        assertEquals(listOf(SlideLayout.Cover, SlideLayout.Statement, SlideLayout.BigNumber, SlideLayout.Source), deck.layouts())
        assertEquals(Slide(SlideLayout.Cover, source.title, detail = "Coast Letters"), deck.slides.first())
        assertEquals(Slide(SlideLayout.Source, source.title, detail = "Mira Holt\nCoast Letters"), deck.slides.last())
        assertEquals("@reader", deck.byline)
        assertEquals("Coast Letters", deck.siteName)
    }

    @Test
    fun theArticlesOwnSentencesStandInQuotationMarks() {
        val reworded = KeyPoint("Before winter came, most of the nets had been sold.", shown = "Most nets were sold before winter.")
        val already = KeyPoint("People call it “the long pause” now.")
        val japanese = KeyPoint("冬の前に網は売られた。")
        val texts = SlideDesigner.deck(brief(nets, reworded, already, japanese)).slides.map { it.text }
        assertEquals("“Most of the nets were sold before winter.”", texts[1])
        assertEquals("Most nets were sold before winter.", texts[2])
        assertEquals("“People call it ‘the long pause’ now.”", texts[3])
        assertEquals("「冬の前に網は売られた。」", texts[4])
    }

    @Test
    fun everyMarkInsideBecomesASingleOne() {
        val texts =
            listOf("He called it \"the long pause\" twice.", "Sie nannte es „die Pause“.", "彼は「海」と言った。", "“All of it was said.”")
                .map { SlideDesigner.deck(brief(KeyPoint(it))).slides[1].text }
        assertEquals(
            listOf("“He called it ‘the long pause’ twice.”", "“Sie nannte es ‚die Pause‘.”", "「彼は『海』と言った。」", "“All of it was said.”"),
            texts,
        )
    }

    @Test
    fun aQuoteSlideHasOnlySingleMarksUnderItsLargeOne() {
        val nested = PostQuote("We called it “the long pause” until spring", "Ona Reis")
        val slide = SlideDesigner.deck(brief(nets, quote = nested), PostKind.Quote).slides[1]
        assertEquals("We called it ‘the long pause’ until spring", slide.text)
        assertEquals("“${slide.text}” Ona Reis.", imageDescription(slide))
    }

    @Test
    fun aLongTextWithMarksInsideKeepsItsMarksWhenSharedOut() {
        val first = "He called the winter “the long pause” in every letter, ${"and again, ".repeat(12)}for years."
        val second = "Nobody read the letters until the harbour was sold, ${"and sold again, ".repeat(8)}to a hotel."
        val texts = SlideDesigner.deck(brief(KeyPoint("$first $second"))).slides.drop(1).dropLast(1).map { it.text }
        assertEquals(2, texts.size)
        assertTrue(texts.all { it.startsWith("“") && it.endsWith("”") && it.count { mark -> mark in "“”" } == 2 })
    }

    @Test
    fun aBigNumberKeepsItsWholeSentence() {
        val slide = SlideDesigner.deck(brief(cost)).slides[1]
        assertEquals("$2.5 billion", slide.figure)
        assertTrue(cost.sentence in slide.text)
    }

    @Test
    fun atMostTwoBigNumbers() {
        val deck = SlideDesigner.deck(brief(cost, ferry, school))
        assertEquals(listOf(SlideLayout.BigNumber, SlideLayout.BigNumber, SlideLayout.Statement), deck.layouts().drop(1).dropLast(1))
    }

    @Test
    fun aSentenceThatIsMostlyAQuoteBecomesAQuoteSlide() {
        val slide = SlideDesigner.deck(brief(nets, said, quote = quote)).slides[2]
        assertEquals(Slide(SlideLayout.Quote, "We waited for the boats until the lamps went out", detail = "Ona Reis"), slide)
    }

    @Test
    fun aQuoteWithoutANamedSpeakerStaysASentence() {
        val slide = SlideDesigner.deck(brief(said, quote = quote.copy(speaker = ""))).slides[1]
        assertEquals(Slide(SlideLayout.Statement, "“‘We waited for the boats until the lamps went out,’ said Ona Reis.”"), slide)
    }

    @Test
    fun withoutATitleTheMainPointOpensAndIsNotRepeated() {
        val deck = SlideDesigner.deck(brief(nets, cost, main = cost, source = source.copy(title = " ")))
        assertEquals("“${cost.sentence}”", deck.slides.first().text)
        assertEquals(1, deck.slides.count { cost.sentence in it.text })
        assertEquals(Slide(SlideLayout.Source, "Mira Holt", detail = "Coast Letters"), deck.slides.last())
    }

    @Test
    fun aPointThatOnlyRepeatsTheTitleIsLeftOut() {
        val deck = SlideDesigner.deck(brief(KeyPoint("Why the harbour went quiet."), nets))
        assertEquals(listOf(SlideLayout.Cover, SlideLayout.Statement, SlideLayout.Source), deck.layouts())
    }

    @Test
    fun oneIdeaIsAShortDeck() {
        val deck = SlideDesigner.deck(brief(nets, cost, ferry, main = cost), PostKind.OneIdea)
        assertEquals(listOf("“${cost.sentence}”", "“${ferry.sentence}”"), deck.slides.drop(1).dropLast(1).map { it.text })
    }

    @Test
    fun oneIdeaLooksBackWhenTheMainPointIsLast() {
        val deck = SlideDesigner.deck(brief(nets, cost, main = cost), PostKind.OneIdea)
        assertEquals(listOf("“${cost.sentence}”", "“${nets.sentence}”"), deck.slides.drop(1).dropLast(1).map { it.text })
    }

    @Test
    fun aQuoteDeckIsTitleQuoteSource() {
        val deck = SlideDesigner.deck(brief(nets, quote = quote), PostKind.Quote)
        assertEquals(listOf(SlideLayout.Cover, SlideLayout.Quote, SlideLayout.Source), deck.layouts())
    }

    @Test
    fun aQuoteDeckWithoutAQuoteShowsOneIdea() {
        assertEquals(
            SlideDesigner.deck(brief(nets, cost), PostKind.OneIdea),
            SlideDesigner.deck(brief(nets, cost), PostKind.Quote),
        )
    }

    @Test
    fun noPointsGiveOnlyTitleAndSource() {
        assertEquals(listOf(SlideLayout.Cover, SlideLayout.Source), SlideDesigner.deck(brief()).layouts())
        assertTrue(SlideDesigner.deck(brief(source = PostSource("", ""))).slides.isEmpty())
    }

    @Test
    fun aMissingSiteNameComesFromTheLink() {
        assertEquals("example.org", SlideDesigner.deck(brief(source = source.copy(siteName = ""))).siteName)
        assertEquals("", SlideDesigner.deck(brief(source = source.copy(siteName = "", url = "not a link"))).siteName)
    }

    @Test
    fun manyPointsKeepTheMainOne() {
        val points = (1..14).map { KeyPoint("Point ${'a' + it} is about the harbour.") }
        val deck = SlideDesigner.deck(PostBrief(source, points, points.last()))
        assertEquals(10, deck.slides.size)
        assertTrue(points.last().sentence in deck.slides[8].text)
    }

    @Test
    fun aLongTextIsSharedOutAtASentenceEnd() {
        val first = "Dr. Holt walked the shore every morning and wrote down which boats were gone, ${"and why, ".repeat(10)}for years."
        val second = "Nobody read the notes until the harbour was sold, ${"and sold again, ".repeat(6)}to a hotel."
        val slides = SlideDesigner.deck(brief(KeyPoint("$first $second"))).slides
        assertEquals(listOf("“$first”", "“$second”"), slides.drop(1).dropLast(1).map { it.text })
    }

    @Test
    fun aSentenceThatNeverFitsIsLeftOutWhole() {
        val endless = KeyPoint("The list went on ${"and on ".repeat(80)}without an end.")
        val deck = SlideDesigner.deck(brief(endless, nets))
        assertEquals(listOf(source.title, "“${nets.sentence}”", source.title), deck.slides.map { it.text })
    }

    @Test
    fun aNumberSlideThatDoesNotFitBecomesASentence() {
        val deck = SlideDesigner.deck(brief(cost))
        val refit = SlideDesigner.fitted(deck) { it, index -> it.slides[index].layout != SlideLayout.BigNumber }
        assertEquals(Slide(SlideLayout.Statement, "“${cost.sentence}”"), refit.slides[1])
    }

    @Test
    fun aTitleIsNeverLeftOut() {
        val deck = SlideDesigner.deck(brief(nets))
        assertEquals(listOf(SlideLayout.Cover, SlideLayout.Source), SlideDesigner.fitted(deck) { _, _ -> false }.layouts())
    }

    @Test
    fun descriptionsSayEverythingOnTheSlides() {
        val words = imageDescriptions(SlideDesigner.deck(brief(nets, cost, said, quote = quote)))
        assertEquals(
            """
            1. Why the harbour went quiet. Coast Letters.

            2. “Most of the nets were sold before winter.”

            3. “The repair cost $2.5 billion.”

            4. “We waited for the boats until the lamps went out” Ona Reis.

            5. Why the harbour went quiet. Mira Holt. Coast Letters.
            """.trimIndent(),
            words,
        )
        assertFalse("null" in words)
    }
}
