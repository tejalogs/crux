package org.crux.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

/** What ordinary text needs against what is behind it (WCAG 2, level AA). */
internal const val TEXT_CONTRAST = 4.5

/** What large text, icons and the edge of something to tap need. */
internal const val ICON_CONTRAST = 3.0

/**
 * The WCAG contrast of [a] on [b], from 1 (the same) to 21 (black on white). A see-through [a] is
 * measured as it looks lying on [b]; [b] itself must be solid.
 */
internal fun contrastRatio(
    a: Color,
    b: Color,
): Double {
    require(b.alpha == 1f) { "The colour behind must be solid, lay it over its page first" }
    val front = a.compositeOver(b).luminance()
    val back = b.luminance()
    return (maxOf(front, back) + 0.05) / (minOf(front, back) + 0.05)
}
