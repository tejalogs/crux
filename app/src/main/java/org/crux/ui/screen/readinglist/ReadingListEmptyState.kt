package org.crux.ui.screen.readinglist

/** Which message the reading list shows when no item is visible. */
internal enum class ReadingListEmptyState {
    /** Nothing has been saved at all. */
    NothingSaved,

    /** Items exist, but none match the search text. */
    NoSearchMatch,

    /** Items exist, but none match the selected folder or filter chip. */
    NoFilterMatch,
}

internal fun readingListEmptyState(
    totalItems: Int,
    searchQuery: String,
): ReadingListEmptyState =
    when {
        totalItems == 0 -> ReadingListEmptyState.NothingSaved
        searchQuery.isNotBlank() -> ReadingListEmptyState.NoSearchMatch
        else -> ReadingListEmptyState.NoFilterMatch
    }
