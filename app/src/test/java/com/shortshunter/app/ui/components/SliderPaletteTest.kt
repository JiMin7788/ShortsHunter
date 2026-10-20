package com.shortshunter.app.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.shortshunter.app.ui.theme.DarkColorScheme
import com.shortshunter.app.ui.theme.LightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U1 (runtime emulator report): slider colors from the 04 §2 schemes read correctly in light and dark — filled part
 * clearly different from the empty part (≥ 3:1, WCAG non-text contrast), ticks visible on both parts, no green
 * `secondaryContainer`, and the empty part never stands out more than the filled part (the dark-mode inversion).
 */
class SliderPaletteTest {

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun assertReadable(name: String, scheme: ColorScheme) {
        val p = sliderPalette(scheme, showTicks = true)
        assertTrue("$name active vs inactive track", contrast(p.activeTrack, p.inactiveTrack) >= 3.0)
        assertTrue("$name thumb vs inactive track", contrast(p.thumb, p.inactiveTrack) >= 3.0)
        assertTrue("$name active ticks", contrast(p.activeTick, p.activeTrack) >= 3.0)
        assertTrue("$name inactive ticks", contrast(p.inactiveTick, p.inactiveTrack) >= 3.0)
        assertNotEquals("$name never the green success container", scheme.secondaryContainer, p.inactiveTrack)
        assertEquals(scheme.primary, p.activeTrack)
        assertEquals(scheme.primary, p.thumb)
    }

    @Test
    fun lightScheme_tracksAndTicksReadable() = assertReadable("light", LightColorScheme)

    @Test
    fun darkScheme_tracksAndTicksReadable() = assertReadable("dark", DarkColorScheme)

    @Test
    fun emptyPart_isNeutralAndCloserToTheBackgroundThanTheFilledPart() {
        // c1_settings1_dark.png: the empty track (primaryContainer #2A3A9E, a saturated brand indigo) read as filled.
        for (scheme in listOf(LightColorScheme, DarkColorScheme)) {
            val p = sliderPalette(scheme, showTicks = true)
            assertEquals(scheme.surfaceVariant, p.inactiveTrack)
            val argb = p.inactiveTrack.toArgb()
            val channels = listOf(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF)
            assertTrue("neutral gray, not a brand hue", channels.max() - channels.min() <= 0x10)
            assertTrue(contrast(p.inactiveTrack, scheme.background) < contrast(p.activeTrack, scheme.background))
        }
    }

    @Test
    fun stepperRows_hideTicks() {
        val p = sliderPalette(DarkColorScheme, showTicks = false)
        assertEquals(Color.Transparent, p.activeTick)
        assertEquals(Color.Transparent, p.inactiveTick)
        assertEquals(DarkColorScheme.surfaceVariant, p.inactiveTrack)
    }

    // ---- TimeRow ----

    @Test
    fun minuteOfDay_fromPicked24hTime() {
        assertEquals(0, minuteOfDay(0, 0))
        assertEquals(23 * 60, minuteOfDay(23, 0))
        assertEquals(7 * 60 + 30, minuteOfDay(7, 30))
        assertEquals(1439, minuteOfDay(23, 59))
    }
}
