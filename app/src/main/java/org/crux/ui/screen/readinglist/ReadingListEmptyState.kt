package org.crux.ui.screen.readinglist

/** Which message the bookmarks show when no item is visible. */
internal enum class ReadingListEmptyState {
    /** Nothing has been saved at all. */
    NothingSaved,

    /** Items exist, but none match the search text. */
    NoSearchMatch,

    /** The open folder holds nothing yet; no filter is to blame. */
    EmptyFolder,

    /** Items exist, but none match the selected filter chip. */
    NoFilterMatch,
}

internal fun readingListEmptyState(
    totalItems: Int,
    searchQuery: String,
    itemsInFolder: Int = totalItems,
): ReadingListEmptyState =
    when {
        totalItems == 0 -> ReadingListEmptyState.NothingSaved
        itemsInFolder == 0 -> ReadingListEmptyState.EmptyFolder
        searchQuery.isNotBlank() -> ReadingListEmptyState.NoSearchMatch
        else -> ReadingListEmptyState.NoFilterMatch
    }
