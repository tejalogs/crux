package org.crux.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec

/*
 * Everything Crux changes about a colour scheme, in one place and without Compose, so that
 * `ThemeContrastTest` can measure what the screens really show.
 */

private object MoreColors {
    val Gray100 = Color(0xFFF5F5F5)
    val Gray400 = Color(0xFFBDBDBD)
    val Gray700 = Color(0xFF616161)
}

/** The indigo of Crux's icon, in the packed form in which the settings keep a colour. */
internal const val BRAND_SEED: ULong = 0xFF4B3BFF00000000uL

/**
 * What stood in the settings before. It was meant to be a cyan, but written in the wrong form it is
 * black, and gave wine red and cyan. Nobody can have picked it: the picker only stores real colours.
 */
private const val OLD_DEFAULT_SEED: ULong = 0x02EBD2uL

/** The scheme without the wallpaper's colours: the picked colour, or Crux's own when none was picked. */
internal fun ownColorScheme(
    seed: ULong,
    dark: Boolean,
    pure: Boolean,
): ColorScheme =
    if (seed == BRAND_SEED || seed == OLD_DEFAULT_SEED) {
        brandColorScheme(dark = dark, pure = pure)
    } else {
        seedColorScheme(seed = Color(seed), dark = dark, pure = pure)
    }

/** One colour speaks, the icon's indigo; everything around it stays quiet. */
private fun brandColorScheme(
    dark: Boolean,
    pure: Boolean,
): ColorScheme {
    val brand = Color(BRAND_SEED)
    val quiet = seedColorScheme(brand, dark, pure, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2021)
    val clear = seedColorScheme(brand, dark, pure, PaletteStyle.Vibrant, ColorSpec.SpecVersion.SPEC_2025)
    return quiet.copy(
        primary = clear.primary,
        onPrimary = clear.onPrimary,
        inversePrimary = clear.inversePrimary,
        surfaceTint = clear.primary,
    )
}

/** The scheme for a chosen colour, when the wallpaper's colours are off or the phone has none. */
internal fun seedColorScheme(
    seed: Color,
    dark: Boolean,
    pure: Boolean,
    style: PaletteStyle = PaletteStyle.Expressive,
    spec: ColorSpec.SpecVersion = ColorSpec.SpecVersion.SPEC_2025,
): ColorScheme =
    dynamicColorScheme(
        seedColor = seed,
        isDark = dark,
        isAmoled = pure,
        specVersion = spec,
        style = style,
    )

/**
 * The scheme every screen gets: page tones first, then paper, then what readable text needs, and last,
 * if wanted, no colour at all.
 */
internal fun ColorScheme.forCrux(
    dark: Boolean,
    pure: Boolean,
    paper: Boolean,
    grayscale: Boolean,
): ColorScheme =
    withPageTones(dark = dark, pure = pure)
        .let { if (paper) it.withPaperTint(dark = dark) else it }
        .withReadableText()
        .let { if (grayscale) it.desaturated(keepPaper = paper) else it }

private fun ColorScheme.withPageTones(
    dark: Boolean,
    pure: Boolean,
): ColorScheme =
    when {
        pure && dark -> withPureColorDarkMode()
        pure -> withPureColorLightMode()
        dark -> copy(background = surfaceContainer, surface = surfaceBright, surfaceContainer = surfaceContainerHighest)
        else -> copy(background = surfaceContainer, surfaceContainer = surfaceContainerHighest)
    }

private fun ColorScheme.withPureColorLightMode(): ColorScheme =
    copy(
        background = MoreColors.Gray100,
        surface = Color.White,
        onBackground = Color.Black,
        onSurface = Color.Black,
        surfaceContainer = Color.White,
        surfaceContainerLow = MoreColors.Gray100,
        surfaceContainerHigh = Color.White,
        surfaceContainerLowest = Color.White,
        surfaceContainerHighest = Color.White,
        onSurfaceVariant = MoreColors.Gray700,
        outlineVariant = Color(0xFFCBD3DE),
        outline = Color(0xFF758092),
    )

private fun ColorScheme.withPureColorDarkMode(): ColorScheme =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceBright = Color(0xFF121316),
        onBackground = Color.White,
        onSurface = Color.White,
        surfaceContainer = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerHigh = Color(0xFF0D0E11),
        surfaceContainerHighest = Color(0xFF16181D),
        surfaceVariant = Color(0xFF121418),
        onSurfaceVariant = MoreColors.Gray400,
        outlineVariant = Color(0xFF33373F),
        outline = Color(0xFF6E7480),
    )

/**
 * The card for something that is on or stands out: a breath of the main colour over the usual card.
 * Its text is [ColorScheme.onSurface] and [ColorScheme.onSurfaceVariant]. A faded container colour
 * must never carry its own text colour: that pair is only readable at full strength.
 */
internal val ColorScheme.quietAccent: Color
    get() = primary.copy(alpha = 0.12f).compositeOver(surfaceContainerHigh)
