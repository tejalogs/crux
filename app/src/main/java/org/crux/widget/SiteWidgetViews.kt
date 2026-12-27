package org.crux.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.os.BundleCompat
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.label

/** Android takes no more layouts than this for one widget. */
private const val MOST_SIZES = 16

/** For a home screen that does not tell the size: four places wide and one high. */
private val USUAL_SIZE = SizeF(250f, 56f)

/** Draws the buttons. Names and icons are those of the app, and nothing here asks a site for anything. */
internal class SiteWidgetViews(
    private val context: Context,
) {
    /** The widget for each size that [options] say it can have, now and with the phone turned. */
    fun widget(
        sites: List<LiveWebSite>,
        options: Bundle,
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java).orEmpty()
            val known = sizes.filter { it.width > 0f && it.height > 0f }
            if (known.isNotEmpty()) return RemoteViews(known.distinct().take(MOST_SIZES).associateWith { layout(sites, it) })
        }
        return RemoteViews(layout(sites, options.landscape()), layout(sites, options.portrait()))
    }

    private fun layout(
        sites: List<LiveWebSite>,
        size: SizeF,
    ): RemoteViews {
        val fill = siteFillFor(sites, size.width, size.height, context.resources.configuration.fontScale)
        return views(R.layout.widget_sites).apply {
            removeAllViews(R.id.widget_sites)
            fill.buttons.chunked(fill.columns).forEach { addView(R.id.widget_sites, row(it, fill)) }
        }
    }

    private fun row(
        buttons: List<WidgetTap>,
        fill: SiteWidgetFill,
    ): RemoteViews =
        views(R.layout.widget_sites_row).apply {
            buttons.forEach { addView(R.id.widget_sites_row, button(it, fill.hasNames)) }
            // Keeps the buttons of a last row that is not full below the others.
            repeat(fill.columns - buttons.size) { addView(R.id.widget_sites_row, views(R.layout.widget_sites_gap)) }
        }

    private fun button(
        tap: WidgetTap,
        hasName: Boolean,
    ): RemoteViews =
        views(R.layout.widget_sites_button).apply {
            val name = tap.buttonName(context)
            setImageViewResource(R.id.widget_site_icon, tap.buttonIcon())
            setTextViewText(R.id.widget_site_name, name)
            setViewVisibility(R.id.widget_site_name, if (hasName) View.VISIBLE else View.GONE)
            setContentDescription(R.id.widget_site, name)
            setOnClickPendingIntent(R.id.widget_site, tap.toPendingIntent(context))
        }

    private fun views(layout: Int) = RemoteViews(context.packageName, layout)
}

internal fun WidgetTap.buttonName(context: Context): String =
    when (this) {
        is WidgetTap.Site -> site.label
        WidgetTap.ReadingList -> context.getString(R.string.home_tab_bookmarks_title)
        WidgetTap.Write -> context.getString(R.string.crux_compose_title)
        WidgetTap.Digest, is WidgetTap.Story -> context.getString(R.string.feed_digest_title)
    }

@DrawableRes
internal fun WidgetTap.buttonIcon(): Int =
    when (this) {
        is WidgetTap.Site -> site.widgetIcon()
        WidgetTap.ReadingList -> R.drawable.widget_icon_reading_list
        WidgetTap.Write -> R.drawable.widget_icon_write
        WidgetTap.Digest, is WidgetTap.Story -> R.drawable.ic_crux_mark
    }

@DrawableRes
private fun LiveWebSite.widgetIcon(): Int =
    when (this) {
        LiveWebSite.X -> R.drawable.widget_icon_x
        LiveWebSite.Instagram -> R.drawable.widget_icon_instagram
        LiveWebSite.LinkedIn -> R.drawable.widget_icon_linkedin
        LiveWebSite.Reddit -> R.drawable.widget_icon_reddit
        LiveWebSite.Mastodon -> R.drawable.widget_icon_mastodon
    }

/** With the phone upright a widget is as narrow and as high as it gets, with the phone on its side the other way round. */
private fun Bundle.portrait() = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

private fun Bundle.landscape() = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

private fun Bundle.size(
    width: String,
    height: String,
): SizeF {
    val told = SizeF(getInt(width).toFloat(), getInt(height).toFloat())
    return if (told.width > 0f && told.height > 0f) told else USUAL_SIZE
}
