package org.crux.rss

import android.content.Context
import android.util.Log
import androidx.core.content.edit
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

private const val REMEMBERED_DAYS = 14L

/** Adds [ids] as shown on [today] and forgets what is older than two weeks. */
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

    fun remember(
        ids: Collection<String>,
        today: Long,
    ) {
        val held = load()
        val next = held.withShown(ids, today)
        if (next != held) preferences.edit { putString(KEY, Json.encodeToString(offeredFormat, next)) }
    }

    private companion object {
        const val KEY = "offered"
        const val TAG = "OfferedStories"
    }
}
