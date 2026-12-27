package org.crux.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import org.crux.R

/** Which layout fits is decided by the height alone, so each is offered for any width and the last one for any height. */
private const val ANY = 40f

/** Draws what the widget says. Colours, sizes and words come from resources, so they follow the phone. */
internal class DigestWidgetViews(
    private val context: Context,
) {
    private val fontScale get() = context.resources.configuration.fontScale

    /**
     * The widget for the room that [options] describe. From Android 12 on the home screen gets one layout for each
     * height and changes between them by itself; before that it gets one for each way to hold the phone.
     */
    fun widget(
        state: DigestWidgetState,
        options: Bundle,
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return RemoteViews(layoutsByHeight(state))
        return RemoteViews(layout(state, fillFor(options.landscapeHeight(), fontScale)), layout(state, fillFor(options.portraitHeight(), fontScale)))
    }

    /** How many stories the widget shows at most, however the phone is held. */
    fun mostStories(options: Bundle): Int = fillFor(maxOf(options.portraitHeight(), options.landscapeHeight()), fontScale).stories

    private fun layoutsByHeight(state: DigestWidgetState): Map<SizeF, RemoteViews> {
        val most = (state as? DigestWidgetState.Stories)?.stories?.size ?: 1
        val low =
            mapOf(
                SizeF(ANY, ANY) to layout(state, LEAST_FILL),
                SizeF(ANY, heightFor(1, fontScale, hasTitleRow = false)) to layout(state, LOW_FILL),
            )
        return low + (1..most).associate { SizeF(ANY, heightFor(it, fontScale)) to layout(state, WidgetFill(stories = it)) }
    }

    internal fun layout(
        state: DigestWidgetState,
        fill: WidgetFill,
    ): RemoteViews = if (state is DigestWidgetState.Stories) stories(state.stories, fill) else note(state, fill)

    private fun stories(
        stories: List<WidgetStory>,
        fill: WidgetFill,
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_digest_stories).apply {
            setViewVisibility(R.id.widget_title_row, visibleIf(fill.hasTitleRow))
            setOnClickPendingIntent(R.id.widget_title_row, WidgetTap.Digest.toPendingIntent(context))
            // Below the title row they stand close to it; alone they stand in the middle.
            if (!fill.hasTitleRow) {
                setInt(R.id.widget_stories, "setGravity", Gravity.CENTER_VERTICAL)
                setViewPadding(R.id.widget_stories, 0, 0, 0, 0)
            }
            removeAllViews(R.id.widget_stories)
            stories.take(fill.stories).forEach { addView(R.id.widget_stories, story(it, fill.titleLines)) }
        }

    private fun story(
        story: WidgetStory,
        titleLines: Int,
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_digest_story).apply {
            setInt(R.id.widget_story_title, "setMaxLines", titleLines)
            setTextViewText(R.id.widget_story_title, story.title)
            setTextViewText(R.id.widget_story_source, story.source)
            setContentDescription(R.id.widget_story, context.getString(R.string.widget_digest_story_description, story.title, story.source))
            setOnClickPendingIntent(R.id.widget_story, WidgetTap.Story(story.id).toPendingIntent(context))
        }

    /** One line, and the whole card opens the place it speaks of: all of these are answered by the Digest's own page. */
    private fun note(
        state: DigestWidgetState,
        fill: WidgetFill,
    ): RemoteViews =
        RemoteViews(context.packageName, if (fill.hasTitleRow) R.layout.widget_digest_note else R.layout.widget_digest_note_low).apply {
            if (fill == LEAST_FILL) setInt(R.id.widget_note, "setMaxLines", leastNoteLines(fontScale))
            setTextViewText(R.id.widget_note, context.getString(state.words()))
            setOnClickPendingIntent(android.R.id.background, WidgetTap.Digest.toPendingIntent(context))
        }
}

private fun visibleIf(isShown: Boolean): Int = if (isShown) View.VISIBLE else View.GONE

@StringRes
private fun DigestWidgetState.words(): Int =
    when (this) {
        DigestWidgetState.Locked -> R.string.widget_digest_locked
        DigestWidgetState.NoFeeds -> R.string.widget_digest_no_feeds
        DigestWidgetState.NotPickedYet -> R.string.widget_digest_not_picked
        DigestWidgetState.NothingPicked -> R.string.widget_digest_none
        DigestWidgetState.AllRead -> R.string.widget_digest_all_read
        is DigestWidgetState.Stories -> R.string.feed_digest_title
    }

/** Android calls the height with the phone upright the greatest one, and the height with it on its side the least. */
private fun Bundle.portraitHeight(): Float = height(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

private fun Bundle.landscapeHeight(): Float = height(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

/** Nothing, or no height at all, is what a home screen says that does not know it yet. */
private fun Bundle.height(name: String): Float = getInt(name).takeIf { it > 0 }?.toFloat() ?: USUAL_HEIGHT
