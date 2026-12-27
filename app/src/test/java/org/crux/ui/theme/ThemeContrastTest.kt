package org.crux.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import kotlin.math.abs
import org.crux.data.model.appearance.AppearanceKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Measures the colours the screens really show: every look (light, dark, pure or not, paper, grey) with
 * palettes made the way Android makes them from a wallpaper, and the way Crux makes them from a colour.
 */
class ThemeContrastTest {
    @Test
    fun `the helper knows the two ends of the scale`() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.White, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.Black.copy(alpha = 0f), Color.White), 0.01)
    }

    @Test
    fun `text can be read on every tone it lies on`() =
        check(TEXT_CONTRAST) { scheme ->
            scheme.tones().flatMap { (tone, behind) ->
                listOf(
                    Pairing("text on $tone", scheme.onSurface, behind),
                    Pairing("quiet text on $tone", scheme.onSurfaceVariant, behind),
                    Pairing("main colour as text on $tone", scheme.primary, behind),
                    Pairing("error text on $tone", scheme.error, behind),
                )
            }
        }

    @Test
    fun `every filled shape carries text that can be read`() =
        check(TEXT_CONTRAST) { scheme ->
            listOf(
                Pairing("primary", scheme.onPrimary, scheme.primary),
                Pairing("secondary", scheme.onSecondary, scheme.secondary),
                Pairing("tertiary", scheme.onTertiary, scheme.tertiary),
                Pairing("error", scheme.onError, scheme.error),
                Pairing("primary container", scheme.onPrimaryContainer, scheme.primaryContainer),
                Pairing("secondary container", scheme.onSecondaryContainer, scheme.secondaryContainer),
                Pairing("tertiary container", scheme.onTertiaryContainer, scheme.tertiaryContainer),
                Pairing("error container", scheme.onErrorContainer, scheme.errorContainer),
                Pairing("surface variant", scheme.onSurfaceVariant, scheme.surfaceVariant),
                Pairing("inverse", scheme.inverseOnSurface, scheme.inverseSurface),
            )
        }

    @Test
    fun `the edge of something to tap can be seen`() =
        check(ICON_CONTRAST) { scheme ->
            listOf(
                Pairing("outline on page", scheme.outline, scheme.background),
                Pairing("outline on card", scheme.outline, scheme.surface),
                Pairing("outline on raised card", scheme.outline, scheme.surfaceContainerHigh),
            )
        }

    /** Only parts one thing from the next, so it needs no 3 to 1, but it must not vanish either. */
    @Test
    fun `the soft edge of a card does not vanish`() =
        check(SOFT_EDGE) { scheme ->
            listOf(
                Pairing("soft edge on page", scheme.outlineVariant, scheme.background),
                Pairing("soft edge on card", scheme.outlineVariant, scheme.surface),
            )
        }

    @Test
    fun `a palette that is readable already keeps its colours`() {
        val scheme = seedColorScheme(Color(0xFF006E1C), dark = false, pure = true).forCrux(dark = false, pure = true, paper = false, grayscale = false)
        assertEquals(scheme.toString(), scheme.withReadableText().toString())
    }

    @Test
    fun `grey is as bright as the colour it stands for`() {
        listOf(Color.Red, Color.Blue, Color(0xFF4B3BFF), Color(0xFFFFC107), Color.Black, Color.White).forEach { color ->
            val gray = color.toGray()
            assertEquals(gray.red, gray.blue, 0f)
            assertTrue("$color", abs(contrastRatio(color, Color.White) - contrastRatio(gray, Color.White)) < 0.1)
        }
    }

    @Test
    fun `without a picked colour Crux wears its own`() {
        assertEquals(Color(0xFF4B3BFF), Color(BRAND_SEED))
        assertEquals(BRAND_SEED, AppearanceKeys.ColorSeed.default)
        val own = ownColorScheme(BRAND_SEED, dark = false, pure = true)
        // The old default was black by mistake and may stand in settings taken over from an older version.
        assertEquals(own.toString(), ownColorScheme(0x02EBD2uL, dark = false, pure = true).toString())
    }

    @Test
    fun `a picked colour stays exactly as it was`() {
        val picked = Color(0xFF006E1C)
        assertEquals(
            seedColorScheme(picked, dark = true, pure = false).toString(),
            ownColorScheme(picked.value, dark = true, pure = false).toString(),
        )
    }

    private data class Pairing(
        val what: String,
        val front: Color,
        val behind: Color,
    )

    private fun ColorScheme.tones() =
        listOf(
            "page" to background,
            "card" to surface,
            "lowest" to surfaceContainerLowest,
            "low" to surfaceContainerLow,
            "container" to surfaceContainer,
            "high" to surfaceContainerHigh,
            "highest" to surfaceContainerHighest,
            "quiet accent" to quietAccent,
        )

    private fun check(
        need: Double,
        pairings: (ColorScheme) -> List<Pairing>,
    ) {
        val tooWeak =
            looks().toList().flatMap { (look, scheme) ->
                pairings(scheme).mapNotNull { pairing ->
                    val ratio = contrastRatio(pairing.front, pairing.behind)
                    if (ratio < need) "%.2f  %s  (%s)".format(ratio, pairing.what, look) else null
                }
            }
        assertTrue("${tooWeak.size} below $need:\n" + tooWeak.sorted().take(25).joinToString("\n"), tooWeak.isEmpty())
    }

    private fun looks(): Sequence<Pair<String, ColorScheme>> =
        sequence {
            for (dark in BOTH) for (pure in BOTH) for (paper in BOTH) for (gray in BOTH) {
                val look = "Crux dark=$dark pure=$pure paper=$paper grey=$gray"
                yield(look to ownColorScheme(BRAND_SEED, dark, pure).forCrux(dark = dark, pure = pure, paper = paper, grayscale = gray))
            }
            for (seed in SEEDS) for ((style, spec) in PALETTES) for (dark in BOTH) for (pure in BOTH) {
                val base = seedColorScheme(Color(seed), dark, pure, style, spec)
                for (paper in BOTH) for (gray in BOTH) {
                    val look = "${seed.toString(16)} $style $spec dark=$dark pure=$pure paper=$paper grey=$gray"
                    yield(look to base.forCrux(dark = dark, pure = pure, paper = paper, grayscale = gray))
                }
            }
        }

    private companion object {
        const val SOFT_EDGE = 1.2
        val BOTH = listOf(false, true)
        val SEEDS = listOf(0xFF4B3BFF, 0xFF006E1C, 0xFFB3261E, 0xFFFFC107, 0xFF808080, 0xFF00BCD4, 0xFFE91E63)
        val PALETTES =
            listOf(
                PaletteStyle.TonalSpot to ColorSpec.SpecVersion.SPEC_2021,
                PaletteStyle.TonalSpot to ColorSpec.SpecVersion.SPEC_2025,
                PaletteStyle.Expressive to ColorSpec.SpecVersion.SPEC_2025,
                PaletteStyle.Vibrant to ColorSpec.SpecVersion.SPEC_2025,
                PaletteStyle.Neutral to ColorSpec.SpecVersion.SPEC_2025,
            )
    }
}
