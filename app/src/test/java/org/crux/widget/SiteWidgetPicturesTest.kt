package org.crux.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Open in Crux" as a home screen would show it. Look at the pictures after each change of a layout. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class SiteWidgetPicturesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val all = listOf(LiveWebSite.X, LiveWebSite.Instagram, LiveWebSite.LinkedIn, LiveWebSite.Reddit, LiveWebSite.Mastodon)

    private fun roomOf(
        width: Int,
        height: Int,
    ) = Bundle().apply {
        listOf(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).forEach { putInt(it, width) }
        listOf(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).forEach { putInt(it, height) }
        // The other one is the widget with the phone on its side.
        putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(width.toFloat(), height.toFloat()), SizeF(width * 1.6f, height * 0.6f)))
    }

    private fun show(
        sites: List<LiveWebSite> = all,
        width: Int = 340,
        height: Int = 72,
    ): View = hostView(context, SiteWidgetViews(context).widget(sites, roomOf(width, height)), width, height)

    private fun View.shown(): List<View> =
        if (visibility != View.VISIBLE) emptyList() else listOf(this) + ((this as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { group.getChildAt(it).shown() } }.orEmpty())

    private fun View.buttons() = shown().filter { it.id == R.id.widget_site }

    private fun picture(
        name: String,
        vararg views: View,
    ) {
        assertTrue(saveWidgetPicture(context, name, views.toList()).length() > 0)
        views.flatMap { it.shown() }.filterIsInstance<TextView>().forEach { text ->
            assertTrue("\u201c${text.text}\u201d is cut off below", text.height >= text.layout.height && text.bottom <= (text.parent as View).height)
            assertEquals("\u201c${text.text}\u201d is shortened", 0, text.layout.getEllipsisCount(0))
        }
        views.flatMap { it.buttons() }.forEach {
            assertTrue("${it.contentDescription} is ${it.width} by ${it.height}", it.width >= context.px(48) && it.height >= context.px(48))
        }
    }

    private fun sizesIn(name: String) =
        picture(
            name,
            show(),
            show(sites = all.take(2)),
            show(sites = emptyList()),
            show(width = 270, height = 56),
            show(width = 340, height = 150),
            show(width = 160, height = 220),
        )

    @Test fun light() = sizesIn("widget-sites")

    @Test
    @Config(qualifiers = "+night")
    fun dark() = sizesIn("widget-sites-dark")

    @Test
    @Config(fontScale = 1.5f)
    fun largeText() = sizesIn("widget-sites-large-text")

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun rightToLeft() = picture("widget-sites-rtl", show(), show(width = 340, height = 150))

    @Test
    @Config(sdk = [28])
    fun olderPhone() = sizesIn("widget-sites-android-9")

    @Test fun inTheListOfWidgets() = preview("widget-sites-preview")

    @Test
    @Config(qualifiers = "+night")
    fun inTheListOfWidgetsDark() = preview("widget-sites-preview-dark")

    private fun preview(name: String) {
        val frame = FrameLayout(context)
        frame.addView(LayoutInflater.from(context).inflate(R.layout.widget_sites_preview, frame, false))
        val old = ImageView(context).apply { setImageDrawable(ContextCompat.getDrawable(context, R.drawable.widget_sites_picture)) }
        listOf(frame, old).forEach { view ->
            view.measure(
                View.MeasureSpec.makeMeasureSpec(context.px(320), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(context.px(80), View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, context.px(320), context.px(80))
        }
        picture(name, frame, old)
    }

    @Test
    fun aScreenReaderHearsEachNameOnceAlsoWithoutNames() {
        val wide = show(height = 150)
        assertEquals(listOf("X", "Instagram", "LinkedIn", "Reddit", "Mastodon", "Bookmarks", "Write once"), wide.buttons().map { it.contentDescription })
        assertTrue(wide.shown().filter { it.importantForAccessibility != View.IMPORTANT_FOR_ACCESSIBILITY_NO }.none { it is TextView || it is ImageView })
        val narrow = show(width = 270, height = 56)
        assertEquals(all.map { it.name }, narrow.buttons().map { it.contentDescription })
        assertTrue(narrow.visibleTexts().isEmpty())
    }

    /** Some home screens tell a size only later, and until then it is nothing by nothing. */
    @Test
    fun aHomeScreenThatTellsNoSizeGetsTheUsualOne() {
        val unknown = Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(0f, 0f))) }
        listOf(unknown, Bundle()).forEach { room ->
            val card = hostView(context, SiteWidgetViews(context).widget(all.take(3), room), width = 340, height = 72)
            assertTrue("${card.buttons().size}", card.buttons().size >= 3)
        }
    }

    /** Nothing about an account, and no numbers: only names that are in the app. */
    @Test
    fun itSaysNamesAndNothingElse() {
        val names = all.map { it.name } + listOf(context.getString(R.string.home_tab_bookmarks_title), context.getString(R.string.crux_compose_title))
        assertEquals(names, show(height = 150).visibleTexts())
    }
}
