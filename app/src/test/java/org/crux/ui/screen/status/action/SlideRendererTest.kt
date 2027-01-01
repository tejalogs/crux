package org.crux.ui.screen.status.action

import android.content.Context
import android.graphics.Bitmap
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideDeck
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

/**
 * Draws the slides with Android's own text code and saves them as `app/build/screens/slide-*.png`, so
 * that they can be looked at. The checks say what a picture alone cannot: nothing is cut or overlaps.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SlideRendererTest {
    private val words get() = SlideWords.from(RuntimeEnvironment.getApplication() as Context)

    private val short =
        listOf(
            Slide(SlideLayout.Cover, "The quiet harbour", detail = "Coast Letters"),
            Slide(SlideLayout.Statement, "“The boats never came back.”"),
            Slide(SlideLayout.BigNumber, "“The new lamps use up to 40% less power.”", figure = "up to 40% less"),
            Slide(SlideLayout.Quote, "We waited until the lamps went out", detail = "Ona Reis"),
            Slide(SlideLayout.Source, "The quiet harbour", detail = "Mira Holt\nCoast Letters"),
        )

    private val long =
        listOf(
            Slide(
                SlideLayout.Cover,
                "Why a small fishing town sold its harbour, bought it back ten years later, " +
                    "and is still arguing about who owns the lighthouse",
                detail = "The Quarterly Review of Coastal Towns and Forgotten Harbours",
            ),
            Slide(
                SlideLayout.Statement,
                "“When the council finally opened the old account books, it found that the harbour had paid for the school, " +
                    "the ferry and both bridges, and that nobody in the room had known about any of it until that very evening.”",
            ),
            Slide(
                SlideLayout.BigNumber,
                "“Over thirty winters the town spent more than $2.5 billion a year on walls that the sea took down again, stone by stone.”",
                figure = "more than $2.5 billion a year",
            ),
            Slide(
                SlideLayout.Quote,
                "You learn to read the water long before you learn to read a book, and when the water changes you know it in your knees, " +
                    "not in the newspaper, and you tell your children to pack before anyone asks",
                detail = "Ona Reis, who ran the ferry for thirty-one years",
            ),
            Slide(
                SlideLayout.Source,
                "Why a small fishing town sold its harbour, bought it back ten years later, " +
                    "and is still arguing about who owns the lighthouse",
                detail = "Mira Holt and Jonas Lindqvist-Abernathy\nThe Quarterly Review of Coastal Towns and Forgotten Harbours",
            ),
        )

    private val german =
        listOf(
            Slide(SlideLayout.Cover, "Die Geschwindigkeitsbegrenzung kam über Nacht", detail = "Küstenbriefe"),
            Slide(SlideLayout.Statement, "“Der Hafenverwaltungsrat hat die Entscheidung über Nacht getroffen.”"),
            Slide(SlideLayout.BigNumber, "“Der Umbau kostet rund 2,5 Milliarden Euro.”", figure = "rund 2,5 Milliarden Euro"),
            Slide(SlideLayout.Quote, "Wir haben gewartet, bis die Lampen ausgingen", detail = "Ona Reis"),
        )

    private val hindi =
        listOf(
            Slide(SlideLayout.Cover, "बंदरगाह अचानक शांत क्यों हो गया", detail = "तट की चिट्ठियाँ"),
            Slide(SlideLayout.Statement, "“ज़्यादातर जाल सर्दियों से पहले ही बिक चुके थे।”"),
            Slide(SlideLayout.BigNumber, "“लगभग 40 प्रतिशत कुएँ सूख गए।”", figure = "लगभग 40 प्रतिशत"),
            Slide(SlideLayout.Quote, "हम तब तक रुके जब तक दीये बुझ नहीं गए", detail = "ओना रेइस"),
        )

    private val japanese =
        listOf(
            Slide(SlideLayout.Cover, "港が静かになった理由を、町の人たちに聞いてみた", detail = "海辺の手紙"),
            Slide(SlideLayout.Statement, "「冬が来る前に、ほとんどの網はもう売られていた。」"),
            Slide(SlideLayout.BigNumber, "「修理には約25億ドルかかった。」", figure = "約25億ドル"),
            Slide(SlideLayout.Quote, "明かりが消えるまで、私たちは船を待っていました", detail = "小野さん"),
        )

    private val arabic = listOf(Slide(SlideLayout.Cover, "لماذا هدأ الميناء فجأة", detail = "رسائل الساحل"))

    private val decks =
        mapOf("short" to short, "long" to long, "german" to german, "hindi" to hindi, "japanese" to japanese, "arabic" to arabic)

    private fun deck(
        slides: List<Slide>,
        template: SlideTemplate = SlideTemplate.Paper,
        byline: String = "",
    ) = SlideDeck(slides, template, byline, siteName = "Coast Letters")

    @Test
    fun drawsEveryLayoutInEveryTemplate() {
        SlideTemplate.entries.forEach { template ->
            listOf("short" to deck(short, template), "long" to deck(long, template, byline = "@reader")).forEach { (name, deck) ->
                saveSheet("slide-$name-${template.name.lowercase()}", deck)
            }
        }
    }

    @Test
    fun drawsOtherLanguages() {
        saveSheet("slide-german", deck(german, SlideTemplate.Fog))
        saveSheet("slide-hindi", deck(hindi, SlideTemplate.Clay))
        saveSheet("slide-japanese", deck(japanese, SlideTemplate.Night))
        saveSheet("slide-arabic", deck(arabic))
    }

    @Test
    fun drawsOneSlideInFullSize() {
        listOf(0, 2, 3).forEach { save("slide-full-$it", SlideRenderer.bitmap(deck(short, byline = "@reader"), it, words = words)) }
    }

    @Test
    fun nothingLeavesTheSlideOrOverlaps() {
        decks.forEach { (name, slides) ->
            SlideTemplate.entries.forEach { template ->
                slides.forEach { slide ->
                    val plan = planSlide(slide, slideTheme(template), words)
                    val at = "$name ${slide.layout} $template"
                    assertTrue("$at does not fit", plan.fits)
                    assertTrue("$at starts too high", plan.texts.minOf { it.top } >= SlideFrame.MARGIN - 1)
                    assertTrue("$at runs into the footer", plan.texts.maxOf { it.bottom } <= SlideFrame.CONTENT_BOTTOM + 1)
                    plan.texts.zipWithNext { above, below -> assertTrue("$at overlaps", above.bottom <= below.top + 1) }
                    plan.bar?.let { bar ->
                        assertTrue("$at: the bar touches a name", plan.texts.first().bottom < bar.top || plan.texts.size == 1)
                    }
                }
            }
        }
    }

    @Test
    fun noWordIsLost() {
        decks.values.flatten().forEach { slide ->
            val shown = planSlide(slide, slideTheme(SlideTemplate.Paper), words).texts.joinToString(" ") { it.words.layout.text }
            (slide.text.split(' ') + slide.detail.lines() + slide.figure.split(' ')).forEach { assertTrue("$it is missing", it in shown) }
        }
    }

    @Test
    fun aFigureStaysOnOneLine() {
        (short + long + german + hindi + japanese).filter { it.layout == SlideLayout.BigNumber }.forEach { slide ->
            val plan = planSlide(slide, slideTheme(SlideTemplate.Fog), words)
            plan.texts.dropLast(1).forEach { assertEquals(it.words.layout.text.toString(), 1, it.words.layout.lineCount) }
        }
    }

    @Test
    fun aTextThatIsTooLongSaysSoAndIsStillWhole() {
        val endless = deck(listOf(Slide(SlideLayout.Statement, "The list went on ${"and on ".repeat(120)}without an end.")))
        assertFalse(SlideRenderer.fits(endless, 0))
        val plan = planSlide(endless.slides[0], slideTheme(endless.template), words)
        assertTrue(plan.texts.single().bottom <= SlideFrame.CONTENT_BOTTOM)
        assertTrue(SlideRenderer.fitted(endless).slides.isEmpty())
    }

    @Test
    fun aVeryLongWordGetsSmallerInsteadOfBroken() {
        val word = deck(listOf(Slide(SlideLayout.Cover, "Rindfleischetikettierungsgesetz")))
        assertTrue(SlideRenderer.fits(word, 0))
        assertEquals(1, planSlide(word.slides[0], slideTheme(word.template), words).texts.single().words.layout.lineCount)
    }

    @Test
    fun anOpeningQuotationMarkHangsInTheMarginAndStaysOnTheSlide() {
        fun hangOf(slide: Slide) = planSlide(slide, slideTheme(SlideTemplate.Paper), words).texts.single().words.hang
        assertTrue(hangOf(short[1]) in 1..SlideFrame.MARGIN.toInt())
        assertTrue(hangOf(japanese[1]) in 1..SlideFrame.MARGIN.toInt())
        assertEquals(0, hangOf(Slide(SlideLayout.Statement, "The boats never came back.")))
    }

    @Test
    fun aSmallPreviewShowsTheWholeSlide() {
        val preview = SlideRenderer.bitmap(deck(short), 0, width = 360, words = words)
        assertEquals(360 to 450, preview.width to preview.height)
    }

    @Test
    fun aSlideThatIsNotThereDrawsNothing() {
        assertTrue(SlideRenderer.fits(deck(short), 99))
        SlideRenderer.bitmap(deck(short), 99, width = 36)
    }

    /** All slides of a deck side by side, half size: one picture to look at for each deck. */
    private fun saveSheet(
        name: String,
        deck: SlideDeck,
    ) {
        val sheet = Bitmap.createBitmap(deck.slides.size * (SHEET_WIDTH + SHEET_GAP), SHEET_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(sheet)
        canvas.drawColor(android.graphics.Color.GRAY)
        deck.slides.indices.forEach { index ->
            val slide = SlideRenderer.bitmap(deck, index, SHEET_WIDTH, words)
            canvas.drawBitmap(slide, (index * (SHEET_WIDTH + SHEET_GAP)).toFloat(), 0f, null)
        }
        save(name, sheet)
    }

    private fun save(
        name: String,
        bitmap: Bitmap,
    ) {
        val file = File("build/screens", "$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private companion object {
        const val SHEET_WIDTH = 432
        const val SHEET_HEIGHT = 540
        const val SHEET_GAP = 12
    }
}
