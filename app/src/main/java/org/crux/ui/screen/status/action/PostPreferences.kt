package org.crux.ui.screen.status.action

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.crux.data.ai.scribe.SlideTemplate

private const val POST_PREFS = "crux_posts"
private const val KEY_TEMPLATE = "slide_template"
private const val KEY_BYLINE = "slide_byline"
private const val LONGEST_BYLINE = 60

/** How the last slides looked and whose name was on them, kept on this phone. Only the post sheet reads it. */
internal class PostPreferences(
    private val prefs: SharedPreferences,
) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences(POST_PREFS, Context.MODE_PRIVATE))

    var template: SlideTemplate
        get() = prefs.getString(KEY_TEMPLATE, null).let { name -> SlideTemplate.entries.firstOrNull { it.name == name } ?: SlideTemplate.Paper }
        set(value) = prefs.edit { putString(KEY_TEMPLATE, value.name) }

    /** The person's own name for the slides; empty when they do not want one there. */
    var byline: String
        get() = prefs.getString(KEY_BYLINE, null).orEmpty()
        set(value) = prefs.edit { if (value.isBlank()) remove(KEY_BYLINE) else putString(KEY_BYLINE, value.take(LONGEST_BYLINE)) }
}
