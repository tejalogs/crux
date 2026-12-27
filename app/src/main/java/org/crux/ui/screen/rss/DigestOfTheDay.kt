package org.crux.ui.screen.rss

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.crux.rss.DIGEST_DAY_KEY
import org.crux.rss.DIGEST_PREFERENCES
import org.crux.rss.DigestReason
import org.crux.rss.OfferedStories
import org.crux.rss.RssArticle
import org.crux.rss.RssDigestEntry
import org.crux.rss.RssDigestRanker

/**
 * One story chosen for the day, by id: its text and read state always come from the feeds.
 *
 * @param reason finished words, as versions before [why] wrote them. Still written, and without a default,
 *   so that such a version can read the note too.
 */
@Serializable
internal data class DigestPick(
    val articleId: String,
    val reason: String,
    val isExplore: Boolean = false,
    val why: DigestReason? = null,
)

/** The stories chosen for [day] (year, month and day as one number). */
@Serializable
internal data class DigestDay(
    val day: Long,
    val picks: List<DigestPick>,
    /** The person asked for exactly these, so nothing but a new day replaces them by itself. */
    val isChosen: Boolean = false,
)

/** A chosen story as the list shows it. */
internal data class DigestStory(
    val article: RssArticle,
    val reason: String,
    val isExplore: Boolean,
    val why: DigestReason? = null,
)

/**
 * The digest has an end. The ranker always offers the best unread stories, so without this every story
 * read would make room for another one and the list would never be finished. Once one of today's picks
 * is read or judged the picks stay as they are until tomorrow, or until the person asks for others.
 *
 * @param judged stories the person did something with, such as a thumb or saving: without them that would
 *   reshuffle the list under their finger.
 */
internal fun nextDigestDay(
    held: DigestDay?,
    today: Long,
    fresh: List<RssDigestEntry>,
    articles: List<RssArticle>,
    judged: Set<String> = emptySet(),
): DigestDay {
    val stories = held?.takeIf { it.day == today }?.stories(articles).orEmpty()
    val isUnderWay = stories.any { it.article.isRead || it.article.id in judged }
    // While the feeds are read from storage there are no fresh picks yet, and an empty day would flash up.
    val keepsHeld = held != null && stories.isNotEmpty() && (held.isChosen || isUnderWay || fresh.isEmpty())
    return if (keepsHeld) held else digestDayOf(today, fresh)
}

internal fun digestDayOf(
    today: Long,
    fresh: List<RssDigestEntry>,
    isChosen: Boolean = false,
): DigestDay = DigestDay(today, fresh.map { DigestPick(it.article.id, reason = "", isExplore = it.isExplore, why = it.reason) }, isChosen)

/** The picks that still exist, in the order they were chosen. */
internal fun DigestDay.stories(articles: List<RssArticle>): List<DigestStory> {
    val byId = articles.associateBy { it.id }
    return picks.mapNotNull { pick -> byId[pick.articleId]?.let { DigestStory(it, pick.reason, pick.isExplore, pick.why) } }
}

/** Coercing turns a reason that only a newer version knows into none, instead of losing the whole day. */
private val digestJson =
    Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

internal fun DigestDay.written(): String = digestJson.encodeToString(DigestDay.serializer(), this)

/** Null for no note or one that cannot be read: the day then simply starts again. */
internal fun digestDayFrom(text: String?): DigestDay? =
    text?.let { runCatching { digestJson.decodeFromString(DigestDay.serializer(), it) }.getOrNull() }

/** Remembers today's picks, so leaving the app and coming back does not deal a new hand. */
internal class DigestDayStore(
    context: Context,
) {
    private val offered = OfferedStories(context)
    private val preferences = context.applicationContext.getSharedPreferences(DIGEST_PREFERENCES, Context.MODE_PRIVATE)

    fun load(): DigestDay? = digestDayFrom(preferences.getString(DIGEST_DAY_KEY, null))

    fun save(day: DigestDay) = preferences.edit().putString(DIGEST_DAY_KEY, day.written()).apply()

    /** Notes that the picks of [day] were on screen, so that they step back on the days after. */
    fun rememberShown(day: DigestDay) = offered.remember(day.picks.map { it.articleId }, day.day)
}

/** Holds today's stories steady while they are read. */
@Stable
internal class DigestKeeper(
    private val store: DigestDayStore,
) {
    var day by mutableStateOf(store.load())
        private set

    /** Others were asked for and there are none; true until the picks change. */
    var hasNoOthers by mutableStateOf(false)
        private set

    /** The picks as the list shows them, with the newest state of each story. */
    fun stories(articles: List<RssArticle>): List<DigestStory> = day?.stories(articles).orEmpty()

    /** Takes the ranker's newest picks, unless today's are already being read. */
    fun follow(
        fresh: List<RssDigestEntry>,
        articles: List<RssArticle>,
        judged: Set<String>,
    ) {
        // Before the feeds are read there is nothing to compare with, and a kept day must survive that.
        if (articles.isEmpty()) return
        keep(nextDigestDay(day, RssDigestRanker.currentDaySeed(), fresh, articles, judged))
    }

    /** The person asked for other stories: these are today's now. With none to give, the list stays as it is. */
    fun replaceWith(fresh: List<RssDigestEntry>) {
        if (fresh.isEmpty()) {
            hasNoOthers = true
            return
        }
        // Asking for others is an answer to the ones on screen, however short the look was.
        markShown()
        keep(digestDayOf(RssDigestRanker.currentDaySeed(), fresh, isChosen = true))
        markShown()
    }

    /** Call once the picks have been looked at, see [CountAsShown]. */
    fun markShown() {
        day?.let(store::rememberShown)
    }

    private fun keep(next: DigestDay) {
        if (next == day) return
        day = next
        hasNoOthers = false
        store.save(next)
    }
}

/** Less is a glance, or a pick that the next feed to arrive pushes out again. */
internal const val LOOKED_AT_AFTER_MS = 5_000L

/** Counts today's picks as shown when they have stayed the same on screen for a while, with nothing being fetched. */
@Composable
internal fun CountAsShown(
    keeper: DigestKeeper,
    isOnScreen: Boolean,
    isSyncing: Boolean,
) {
    LaunchedEffect(keeper, keeper.day, isOnScreen, isSyncing) {
        if (!isOnScreen || isSyncing) return@LaunchedEffect
        delay(LOOKED_AT_AFTER_MS)
        keeper.markShown()
    }
}

@Composable
internal fun rememberDigestKeeper(
    fresh: List<RssDigestEntry>,
    articles: List<RssArticle>,
    judged: Set<String>,
): DigestKeeper {
    val context = LocalContext.current
    val keeper = remember(context) { DigestKeeper(DigestDayStore(context)) }
    LaunchedEffect(keeper, fresh, articles, judged) { keeper.follow(fresh, articles, judged) }
    return keeper
}
