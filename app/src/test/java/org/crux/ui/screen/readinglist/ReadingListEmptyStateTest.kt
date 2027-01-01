package org.crux.ui.screen.readinglist

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingListEmptyStateTest {
    @Test
    fun nothingSavedWinsEvenWithSearchText() {
        assertEquals(ReadingListEmptyState.NothingSaved, readingListEmptyState(totalItems = 0, searchQuery = "cats"))
        assertEquals(ReadingListEmptyState.NothingSaved, readingListEmptyState(totalItems = 0, searchQuery = ""))
    }

    @Test
    fun searchTextWithItemsIsANoMatch() {
        assertEquals(ReadingListEmptyState.NoSearchMatch, readingListEmptyState(totalItems = 3, searchQuery = "cats"))
    }

    @Test
    fun blankSearchWithItemsMeansAFilterHidesThem() {
        assertEquals(ReadingListEmptyState.NoFilterMatch, readingListEmptyState(totalItems = 3, searchQuery = "  "))
    }

    /** "Nothing here with this filter" was said of a folder that simply had nothing in it. */
    @Test
    fun anEmptyFolderIsNotBlamedOnAFilter() {
        assertEquals(ReadingListEmptyState.EmptyFolder, readingListEmptyState(totalItems = 3, searchQuery = "", itemsInFolder = 0))
        assertEquals(ReadingListEmptyState.NoFilterMatch, readingListEmptyState(totalItems = 3, searchQuery = "", itemsInFolder = 2))
        assertEquals(ReadingListEmptyState.NothingSaved, readingListEmptyState(totalItems = 0, searchQuery = "", itemsInFolder = 0))
    }
}
