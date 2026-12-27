package org.crux.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** 4.5 to 1 is what ordinary text needs (WCAG 2, level AA); a little more, so rounding cannot undo it. */
private const val READABLE = 4.55f
private const val STEPS = 20

private fun contrast(
    a: Color,
    b: Color,
): Float {
    val first = a.luminance() + 0.05f
    val second = b.luminance() + 0.05f
    return if (first > second) first / second else second / first
}

/** This colour if it can be read on all of [behind], else the nearest step towards [end] that can. */
private fun Color.readableOn(
    behind: List<Color>,
    end: Color,
): Color =
    (0..STEPS)
        .asSequence()
        .map { step -> lerp(this, end, step / STEPS.toFloat()) }
        .firstOrNull { candidate -> behind.all { contrast(candidate, it) >= READABLE } }
        ?: end

private fun Color.readableOn(behind: Color): Color =
    readableOn(listOf(behind), if (behind.luminance() > MIDDLE) Color.Black else Color.White)

/** Where black and white stand out equally well. */
private const val MIDDLE = 0.18f

/**
 * Makes sure that every text colour can be read on what it is used on. Most palettes pass as they are
 * and come out unchanged. But the colours come from the wallpaper, from any colour a person picked and
 * from Android's own versions of the rules, and Crux lays text on tones those rules never paired.
 */
internal fun ColorScheme.withReadableText(): ColorScheme {
    val behind =
        listOf(
            background,
            surface,
            surfaceContainerLowest,
            surfaceContainerLow,
            surfaceContainer,
            surfaceContainerHigh,
            surfaceContainerHighest,
            quietAccent,
        )
    return copy(
        onSurfaceVariant = onSurfaceVariant.readableOn(behind + surfaceVariant, onSurface),
        primary = primary.readableOn(behind, onSurface),
        error = error.readableOn(behind, onSurface),
    ).withReadableContainers()
}

private fun ColorScheme.withReadableContainers(): ColorScheme =
    copy(
        onPrimary = onPrimary.readableOn(primary),
        onSecondary = onSecondary.readableOn(secondary),
        onTertiary = onTertiary.readableOn(tertiary),
        onError = onError.readableOn(error),
        onPrimaryContainer = onPrimaryContainer.readableOn(primaryContainer),
        onSecondaryContainer = onSecondaryContainer.readableOn(secondaryContainer),
        onTertiaryContainer = onTertiaryContainer.readableOn(tertiaryContainer),
        onErrorContainer = onErrorContainer.readableOn(errorContainer),
        inverseOnSurface = inverseOnSurface.readableOn(inverseSurface),
    )
