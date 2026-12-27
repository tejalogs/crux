package org.crux.ui.screen.status.action

import org.crux.data.ai.scribe.CarouselSlide

/**
 * The slides to show after a merge, and the positions in [slides] the user edited by hand.
 */
internal data class CarouselSlideMergeResult(
    val slides: List<CarouselSlide>,
    val editedIndices: Set<Int>,
)

/**
 * Puts a newly generated deck in place without losing slides the user edited by hand.
 *
 * - A position the user edited keeps the user's slide.
 * - Every other position takes the generated slide.
 * - If the generated deck is shorter, unedited slides past its end are dropped. Edited slides
 *   past its end are kept, in order, at the end of the deck.
 *
 * Slide numbers (`index`, `totalSlides`) are rewritten to match the merged deck.
 */
internal fun mergeGeneratedSlides(
    current: List<CarouselSlide>,
    generated: List<CarouselSlide>,
    editedIndices: Set<Int>,
): CarouselSlideMergeResult {
    val edited = editedIndices.filter { it in current.indices }.toSet()
    if (edited.isEmpty()) {
        return CarouselSlideMergeResult(slides = generated, editedIndices = emptySet())
    }

    val inRange =
        generated.mapIndexed { position, slide ->
            if (position in edited) current[position] else slide
        }
    val keptPastEnd =
        edited
            .filter { it >= generated.size }
            .sorted()
            .map { current[it] }
    val merged = inRange + keptPastEnd
    val total = merged.size
    val renumbered =
        merged.mapIndexed { position, slide ->
            slide.copy(index = position + 1, totalSlides = total)
        }
    val inRangeEdited = edited.filter { it < generated.size }
    val movedEdited = keptPastEnd.indices.map { generated.size + it }
    return CarouselSlideMergeResult(
        slides = renumbered,
        editedIndices = (inRangeEdited + movedEdited).toSet(),
    )
}
