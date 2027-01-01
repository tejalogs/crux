package org.crux.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.crux.MainActivity
import org.crux.ui.screen.home.LiveWebSite

/**
 * What a tap on a widget asks of the app. Any app can start [MainActivity], so an intent only names a place, or
 * a story by its id, which the app then looks up in its own storage, or one of the five sites by its name in Crux.
 * An address or a text is never taken from it.
 */
internal sealed interface WidgetTap {
    /** The day's picks. */
    data object Digest : WidgetTap

    /** One stored story, in the reader. */
    data class Story(
        val articleId: String,
    ) : WidgetTap

    /** The tab of one site. */
    data class Site(
        val site: LiveWebSite,
    ) : WidgetTap

    data object ReadingList : WidgetTap

    /** An empty post, to write once for several sites. */
    data object Write : WidgetTap
}

private const val ACTION_OPEN_DIGEST = "org.crux.widget.action.OPEN_DIGEST"
private const val ACTION_OPEN_STORY = "org.crux.widget.action.OPEN_STORY"
private const val ACTION_OPEN_SITE = "org.crux.widget.action.OPEN_SITE"
private const val ACTION_OPEN_READING_LIST = "org.crux.widget.action.OPEN_READING_LIST"
private const val ACTION_WRITE = "org.crux.widget.action.WRITE"
private const val EXTRA_ARTICLE_ID = "org.crux.widget.extra.ARTICLE_ID"
private const val EXTRA_SITE = "org.crux.widget.extra.SITE"

/** Feeds choose the ids themselves, and some use whole addresses. Anything longer than this is not one of theirs. */
private const val MAX_ID_LENGTH = 4_096

/** Null when [intent] is not from a widget. One that names no story, or no site that Crux knows, leads to the Digest. */
internal fun widgetTapFrom(intent: Intent?): WidgetTap? =
    when (intent?.action) {
        ACTION_OPEN_DIGEST -> WidgetTap.Digest
        ACTION_OPEN_STORY ->
            intent
                .getStringExtra(EXTRA_ARTICLE_ID)
                ?.takeIf { it.isNotBlank() && it.length <= MAX_ID_LENGTH }
                ?.let(WidgetTap::Story)
                ?: WidgetTap.Digest
        ACTION_OPEN_SITE -> intent.getStringExtra(EXTRA_SITE)?.let(LiveWebSite::fromName)?.let(WidgetTap::Site) ?: WidgetTap.Digest
        ACTION_OPEN_READING_LIST -> WidgetTap.ReadingList
        ACTION_WRITE -> WidgetTap.Write
        else -> null
    }

internal fun WidgetTap.toIntent(context: Context): Intent {
    val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return when (this) {
        WidgetTap.Digest -> intent.setAction(ACTION_OPEN_DIGEST)
        is WidgetTap.Story -> intent.setAction(ACTION_OPEN_STORY).putExtra(EXTRA_ARTICLE_ID, articleId)
        is WidgetTap.Site -> intent.setAction(ACTION_OPEN_SITE).putExtra(EXTRA_SITE, site.name)
        WidgetTap.ReadingList -> intent.setAction(ACTION_OPEN_READING_LIST)
        WidgetTap.Write -> intent.setAction(ACTION_WRITE)
    }
}

/**
 * Android keeps one pending intent for all that differ in nothing but their extras, and then every row would open
 * the same story or site. So each asks with a number of its own, and with its id where Android compares that too.
 */
internal fun WidgetTap.toPendingIntent(context: Context): PendingIntent {
    val id =
        when (this) {
            is WidgetTap.Story -> articleId
            is WidgetTap.Site -> site.name
            WidgetTap.Digest, WidgetTap.ReadingList, WidgetTap.Write -> null
        }
    val intent = toIntent(context)
    if (id != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) intent.identifier = id
    return PendingIntent.getActivity(context, id.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
