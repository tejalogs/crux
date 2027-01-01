package org.crux.ui.screen.status.action

import org.crux.data.ai.scribe.SlideTemplate
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class SlideThemeTest {
    @Test
    fun everyTextColourIsEasyToRead() {
        SlideTemplate.entries.forEach { template ->
            val colors = slideColors(template)
            listOf(colors.text, colors.muted, colors.accent).forEach { color ->
                val contrast = contrast(color, colors.background)
                assertTrue("$template: ${Integer.toHexString(color)} has only $contrast", contrast >= 4.5)
            }
        }
    }

    /** The WCAG formula. */
    private fun contrast(
        one: Int,
        other: Int,
    ): Double {
        val (dark, light) = listOf(brightness(one), brightness(other)).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun brightness(color: Int): Double =
        listOf(16 to 0.2126, 8 to 0.7152, 0 to 0.0722).sumOf { (shift, weight) ->
            val part = ((color shr shift) and 0xFF) / 255.0
            weight * if (part <= 0.04045) part / 12.92 else ((part + 0.055) / 1.055).pow(2.4)
        }
}
