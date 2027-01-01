package org.crux.rss

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.crux.common.SafeLog
import java.time.LocalDate

/** Where today's picks and the memory of earlier ones are kept. */
internal const val DIGEST_PREFERENCES = "digest_of_the_day"

/** The days on which each story was shown, by article id. A day is year, month and day as one number. */
internal typealias OfferedDays = Map<String, List<Long>>

/** The stories chosen for a day are written down under this name, see [OfferedStories.heldOn]. */
internal const val DIGEST_DAY_KEY = "day"

/** Longer than any story can be offered. With less, one nobody wanted would come back as new. */
private const val REMEMBERED_DAYS = FeedRhythm.MAX_WINDOW_DAYS.toLong() + 1

/** Adds [ids] as shown on [today] and forgets the days that no longer matter. */
internal fun OfferedDays.withShown(
    ids: Collection<String>,
    today: Long,
): OfferedDays {
    val added = ids.toSet()
    return (keys + added)
        .associateWith { id -> (this[id].orEmpty() + if (id in added) listOf(today) else emptyList()).distinct() }
        .mapValues { (_, days) -> days.filter { epochDay(today) - epochDay(it) < REMEMBERED_DAYS } }
        .filterValues { it.isNotEmpty() }
}

/** On how many days before [today] each story was shown. Today does not count, or the list would change under the reader. */
internal fun OfferedDays.timesBefore(today: Long): Map<String, Int> =
    mapValues { (_, days) -> days.count { it < today && epochDay(today) - epochDay(it) < REMEMBERED_DAYS } }.filterValues { it > 0 }

internal fun OfferedDays.shownOn(today: Long): Set<String> = filterValues { today in it }.keys

private fun epochDay(day: Long): Long =
    LocalDate.of((day / 10_000).toInt(), (day / 100 % 100).toInt(), (day % 100).toInt()).toEpochDay()

private val offeredFormat = MapSerializer(String.serializer(), ListSerializer(Long.serializer()))

/** The two things needed here from the day the list holds; everything else in the note is its own affair. */
@Serializable
private data class HeldDay(
    val day: Long,
    val picks: List<HeldPick> = emptyList(),
)

@Serializable
private data class HeldPick(
    val articleId: String,
)

private val heldDayFormat = Json { ignoreUnknownKeys = true }

/** Remembers which stories the Digest has shown, so that one nobody wanted does not come back every morning. */
internal class OfferedStories(
    context: Context,
) {
    private val preferences = context.applicationContext.getSharedPreferences(DIGEST_PREFERENCES, Context.MODE_PRIVATE)

    fun load(): OfferedDays {
        val text = preferences.getString(KEY, null) ?: return emptyMap()
        return runCatching { Json.decodeFromString(offeredFormat, text) }
            .onFailure { Log.w(TAG, "Starting a new memory of offered stories: ${SafeLog.describe(it)}") }
            .getOrDefault(emptyMap())
    }

    /** The list and the repository both write here, so reading, adding and writing is one step. */
    fun remember(
        ids: Collection<String>,
        today: Long,
    ) = synchronized(LOCK) {
        val held = load()
        val next = held.withShown(ids, today)
        if (next != held) preferences.edit { putString(KEY, Json.encodeToString(offeredFormat, next)) }
    }

    /** The stories the list holds for [today], also when an earlier version of the app chose them. */
    fun heldOn(today: Long): Set<String> {
        val text = preferences.getString(DIGEST_DAY_KEY, null) ?: return emptySet()
        return runCatching { heldDayFormat.decodeFromString(HeldDay.serializer(), text) }
            .onFailure { Log.w(TAG, "The day's picks cannot be read: ${SafeLog.describe(it)}") }
            .getOrNull()
            ?.takeIf { it.day == today }
            ?.picks
            ?.mapTo(HashSet()) { it.articleId }
            .orEmpty()
    }

    private companion object {
        const val KEY = "offered"
        const val TAG = "OfferedStories"
        val LOCK = Any()
    }
}
