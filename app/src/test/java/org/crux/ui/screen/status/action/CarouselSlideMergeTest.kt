package org.crux.ui.screen.status.action

import org.crux.data.ai.scribe.CarouselSlide
import org.junit.Assert.assertEquals
import org.junit.Test

class CarouselSlideMergeTest {
    private fun deck(
        prefix: String,
        count: Int,
    ): List<CarouselSlide> =
        (1..count).map { n ->
            CarouselSlide(
                index = n,
                totalSlides = count,
                kicker = "K$n",
                headline = "$prefix headline $n",
                body = "$prefix body $n",
            )
        }

    @Test
    fun noEditsTakesGeneratedDeckAsIs() {
        val generated = deck("new", 3)
        val result = mergeGeneratedSlides(deck("old", 4), generated, emptySet())
        assertEquals(generated, result.slides)
        assertEquals(emptySet<Int>(), result.editedIndices)
    }

    @Test
    fun keepsEditedSlideAndReplacesTheRest() {
        val current = deck("old", 3).toMutableList()
        current[1] = current[1].copy(headline = "mine")
        val result = mergeGeneratedSlides(current, deck("new", 3), setOf(1))

        assertEquals(listOf("new headline 1", "mine", "new headline 3"), result.slides.map { it.headline })
        assertEquals(setOf(1), result.editedIndices)
    }

    @Test
    fun shrinkingDeckDropsUneditedExtrasFirst() {
        val result = mergeGeneratedSlides(deck("old", 5), deck("new", 3), setOf(0))

        assertEquals(listOf("old headline 1", "new headline 2", "new headline 3"), result.slides.map { it.headline })
        assertEquals(setOf(0), result.editedIndices)
    }

    @Test
    fun shrinkingDeckKeepsEditedSlidesPastTheEndAtTheEnd() {
        val result = mergeGeneratedSlides(deck("old", 5), deck("new", 2), setOf(1, 4))

        assertEquals(
            listOf("new headline 1", "old headline 2", "old headline 5"),
            result.slides.map { it.headline },
        )
        assertEquals(setOf(1, 2), result.editedIndices)
        assertEquals(listOf(1, 2, 3), result.slides.map { it.index })
        assertEquals(listOf(3, 3, 3), result.slides.map { it.totalSlides })
    }

    @Test
    fun growingDeckAddsNewSlidesAfterEditedOnes() {
        val result = mergeGeneratedSlides(deck("old", 2), deck("new", 4), setOf(1))

        assertEquals(
            listOf("new headline 1", "old headline 2", "new headline 3", "new headline 4"),
            result.slides.map { it.headline },
        )
        assertEquals(listOf(4, 4, 4, 4), result.slides.map { it.totalSlides })
    }

    @Test
    fun ignoresEditedIndicesOutsideTheCurrentDeck() {
        val generated = deck("new", 2)
        val result = mergeGeneratedSlides(deck("old", 2), generated, setOf(7))
        assertEquals(generated, result.slides)
        assertEquals(emptySet<Int>(), result.editedIndices)
    }
}
