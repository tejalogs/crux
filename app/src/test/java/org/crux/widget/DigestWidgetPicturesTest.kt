package org.crux.widget

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.crux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every state of the widget as a home screen would show it. Look at the pictures after each change of a layout. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class DigestWidgetPicturesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val stories =
        DigestWidgetState.Stories(
            listOf(
                WidgetStory("1", "How rivers remember their old paths", "Field Notes"),
                WidgetStory("2", "A rather long headline about a rather small thing that goes on for quite a while and then a little longer", "The Quarterly Review of Unusua\u2026"),
                WidgetStory("3", "Small programs that lasted thirty years", "Plain Engineering"),
            ),
        )

    private fun show(
        state: DigestWidgetState,
        height: Int,
        width: Int = 340,
    ): View = hostView(context, DigestWidgetViews(context).widget(state, roomOf(height)), width, height)

    private fun picture(
        name: String,
        vararg views: View,
    ) {
        assertTrue(saveWidgetPicture(context, name, views.toList()).length() > 0)
        views.forEach(::assertNothingIsCutOff)
    }

    /** Text may end in three dots, but no line may be cut through by the edge of its row or of the card. */
    private fun assertNothingIsCutOff(card: View) {
        card.shown().filterIsInstance<TextView>().forEach { text ->
            val parent = text.parent as View
            assertTrue("\u201c${text.text}\u201d is ${text.layout.height} high in ${text.height}", text.height >= text.layout.height)
            assertTrue("\u201c${text.text}\u201d reaches past its row", text.top >= 0 && text.bottom <= parent.height)
        }
    }

    private fun View.shown(): List<View> =
        if (visibility != View.VISIBLE) emptyList() else listOf(this) + ((this as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { group.getChildAt(it).shown() } }.orEmpty())

    private fun View.storyCount() = shown().count { it.id == R.id.widget_story }

    private fun storiesIn(name: String) {
        val scale = context.resources.configuration.fontScale
        val cards = (1..3).map { show(stories, height = heightFor(it, scale).toInt() + 2) }
        assertEquals("each height gets as many as fit", listOf(1, 2, 3), cards.map { it.storyCount() })
        val low = show(stories, height = heightFor(1, scale, hasTitleRow = false).toInt() + 2)
        val least = show(stories, height = 80)
        assertEquals(listOf(1, 1), listOf(low, least).map { it.storyCount() })
        picture(name, *cards.toTypedArray(), low, least)
        cards.flatMap { it.shown() }.filter { it.isClickable }.forEach { assertTrue("${it.height}", it.height >= context.px(48)) }
    }

    private fun notesIn(name: String) {
        val states = listOf(DigestWidgetState.AllRead, DigestWidgetState.NoFeeds, DigestWidgetState.NotPickedYet, DigestWidgetState.NothingPicked, DigestWidgetState.Locked)
        picture(name, *states.map { show(it, height = 150) }.toTypedArray(), show(DigestWidgetState.NotPickedYet, height = 80), show(DigestWidgetState.NotPickedYet, height = 150, width = 160))
    }

    @Test fun light() = storiesIn("widget-digest")

    @Test
    @Config(qualifiers = "+night")
    fun dark() = storiesIn("widget-digest-dark")

    @Test
    @Config(fontScale = 1.5f)
    fun largeText() = storiesIn("widget-digest-large-text")

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun rightToLeft() = storiesIn("widget-digest-rtl")

    @Test
    @Config(sdk = [28])
    fun olderPhone() = storiesIn("widget-digest-android-9")

    @Test fun notes() = notesIn("widget-digest-notes")

    @Test
    @Config(qualifiers = "+night")
    fun notesDark() = notesIn("widget-digest-notes-dark")

    @Test
    @Config(fontScale = 1.5f)
    fun notesLargeText() = picture("widget-digest-notes-large-text", show(DigestWidgetState.NotPickedYet, height = 170), show(DigestWidgetState.AllRead, height = 170))

    @Test
    @Config(fontScale = 2f)
    fun notesInLittleRoomWithTheLargestText() = notesInLittleRoom("widget-digest-notes-small-largest-text")

    @Test
    @Config(fontScale = 2f, sdk = [28])
    fun notesInLittleRoomOnAnOlderPhone() = notesInLittleRoom("widget-digest-notes-small-android-9")

    @Test
    @Config(fontScale = 1.5f)
    fun notesInLittleRoomWithLargeText() = notesInLittleRoom("widget-digest-notes-small-large-text")

    /** The size it is first placed at has room for all the words; the smallest it can be made may end in three dots. */
    private fun notesInLittleRoom(name: String) {
        val states = listOf(DigestWidgetState.NotPickedYet, DigestWidgetState.NothingPicked, DigestWidgetState.Locked)
        val placed = states.map { show(it, width = 180, height = 110) }
        picture(name, *placed.toTypedArray(), *states.map { show(it, width = 110, height = 80) }.toTypedArray())
        placed.flatMap { it.shown() }.filterIsInstance<TextView>().forEach { text ->
            assertEquals("\u201c${text.text}\u201d is shortened", 0, text.layout.getEllipsisCount(text.layout.lineCount - 1))
        }
    }

    @Test
    @Config(sdk = [28])
    fun aHomeScreenThatTellsNoSizeStillGetsTheWayToTheDigest() {
        val card = hostView(context, DigestWidgetViews(context).widget(stories, Bundle()), width = 340, height = 180)
        assertEquals(1, card.storyCount())
        assertTrue(card.shown().any { it.id == R.id.widget_title_row })
    }

    /** One story in a card for three, and a card much taller than it needs to be. */
    @Test
    fun roomToSpare() {
        val one = DigestWidgetState.Stories(stories.stories.take(1))
        picture("widget-digest-room", show(one, height = 300), show(stories, height = 420))
    }

    @Test fun inTheListOfWidgets() = preview("widget-digest-preview")

    @Test
    @Config(qualifiers = "+night")
    fun inTheListOfWidgetsDark() = preview("widget-digest-preview-dark")

    private fun preview(name: String) {
        val frame = FrameLayout(context)
        val card = LayoutInflater.from(context).inflate(R.layout.widget_digest_preview, frame, false)
        frame.addView(card)
        val old = ImageView(context).apply { setImageDrawable(ContextCompat.getDrawable(context, R.drawable.widget_digest_picture)) }
        listOf(frame to 180, old to 180).forEach { (view, height) ->
            view.measure(
                View.MeasureSpec.makeMeasureSpec(context.px(300), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(context.px(height), View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, context.px(300), context.px(height))
        }
        picture(name, frame, old)
    }

    @Test fun wordsCanBeRead() = checkContrast()

    @Test
    @Config(qualifiers = "+night")
    fun wordsCanBeReadInTheDark() = checkContrast()

    private fun checkContrast() {
        val card = context.getColor(R.color.widget_card)
        assertTrue(contrast(context.getColor(R.color.widget_text), card) >= 7.0)
        assertTrue(contrast(context.getColor(R.color.widget_text_quiet), card) >= 4.5)
        assertTrue(contrast(context.getColor(R.color.widget_accent), card) >= 4.5)
    }

    @Test
    fun aScreenReaderHearsWhatIsThere() {
        val said = show(stories, height = TALL).shown().filter { it.isClickable }.map { it.contentDescription.toString() }
        assertEquals("Open today\u2019s digest", said.first())
        assertEquals("How rivers remember their old paths, from Field Notes", said[1])
        assertEquals("the title row and each story, once", 4, said.size)
    }
}
