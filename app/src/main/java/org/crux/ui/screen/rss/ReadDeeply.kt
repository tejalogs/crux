package org.crux.ui.screen.rss

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.crux.rss.READING_WORDS_PER_MINUTE
import org.crux.rss.RssDocument
import org.crux.rss.countWords

private const val MIN_READING_SECONDS = 20
private const val SHARE_OF_READING_TIME = 0.35
private const val FAR_DOWN = 0.7f

/** Someone who comes back to an article opens it where they left it, so being far down is not enough. */
private const val MIN_WAY_READ = 0.1f

/** A flick to the end and back within this time says that it was not wanted, not that it was read. */
private const val MIN_SECONDS_FOR_SCROLL = 10

/** One stay with a loaded article: time with it in front, and how far down it went. */
internal data class ReadingStay(
    val seconds: Int = 0,
    val startedAt: Float? = null,
    val furthest: Float = 0f,
) {
    /** One more second in front, now at [place] from 0 to 1. */
    fun oneSecondLater(place: Float): ReadingStay =
        copy(seconds = seconds + 1, startedAt = startedAt ?: place, furthest = maxOf(furthest, place))

    /** Long enough for an article of this length, or read well past the middle. */
    fun isReadDeeply(words: Int): Boolean {
        val needed = maxOf(MIN_READING_SECONDS.toDouble(), SHARE_OF_READING_TIME * words * 60 / READING_WORDS_PER_MINUTE)
        val wentThrough = furthest >= FAR_DOWN && furthest - (startedAt ?: furthest) >= MIN_WAY_READ
        return seconds >= needed || (wentThrough && seconds >= MIN_SECONDS_FOR_SCROLL)
    }
}

/**
 * Calls [onReadDeeply] once the article was really read: loaded, in front, and for long enough or far
 * enough. The digest learns from it, so a page left open or one that never loaded must not count.
 *
 * @param document the loaded article, or null while there is none.
 * @param isSettled whether the place where it was last left has been restored.
 */
@Composable
internal fun RecordReadDeeply(
    url: String,
    document: RssDocument?,
    isSettled: Boolean,
    scrollState: ScrollState,
    onReadDeeply: suspend () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnReadDeeply by rememberUpdatedState(onReadDeeply)
    val words = remember(document) { document?.let { countWords(it.textContent) } }
    LaunchedEffect(url, words, isSettled, lifecycleOwner) {
        if (words == null || !isSettled) return@LaunchedEffect
        var stay = ReadingStay()
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (!stay.isReadDeeply(words)) {
                delay(ONE_SECOND_MILLIS)
                stay = stay.oneSecondLater(scrollFractionOf(scrollState.value, scrollState.maxValue))
                if (stay.isReadDeeply(words)) latestOnReadDeeply()
            }
        }
    }
}

private const val ONE_SECOND_MILLIS = 1_000L
