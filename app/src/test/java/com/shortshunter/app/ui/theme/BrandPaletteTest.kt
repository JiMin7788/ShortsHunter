package com.shortshunter.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** AC1/AC3: alert palette equals 04 §2 "Alert palette" (opaque ARGB); L-Z1: white body text is readable on it. */
class BrandPaletteTest {

    private fun argb(hex: String): Int = (0xFF000000L or hex.removePrefix("#").toLong(16)).toInt()

    @Test
    fun alertPalette_matchesDesignTable() {
        assertEquals(argb("#B35C00"), BrandPalette.ALERT_WARNING) // L-Z1 (was #E68A00, 2.6:1)
        assertEquals(argb("#D32F2F"), BrandPalette.ALERT_SIREN)
        assertEquals(argb("#6A0F0F"), BrandPalette.ALERT_SIREN_FLASH)
        assertEquals(argb("#1A237E"), BrandPalette.ALERT_SLEEP)
        assertEquals(argb("#00695C"), BrandPalette.ALERT_INFO)
        assertEquals(argb("#424242"), BrandPalette.ALERT_HINT)
    }

    @Test
    fun brandPrimary_andOnAlertWhite() {
        assertEquals(argb("#3F51B5"), BrandPalette.BRAND_PRIMARY)
        assertEquals(argb("#FFFFFF"), BrandPalette.ON_ALERT)
    }

    /** WCAG 2 relative luminance of an opaque ARGB color. */
    private fun luminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = (argb shr shift and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun whiteBodyText_isAtLeast4_5to1_onEveryAlertCard() {
        val cards = mapOf(
            "warning" to BrandPalette.ALERT_WARNING,
            "siren" to BrandPalette.ALERT_SIREN,
            "sirenFlash" to BrandPalette.ALERT_SIREN_FLASH,
            "sleep" to BrandPalette.ALERT_SLEEP,
            "info" to BrandPalette.ALERT_INFO,
            "hint" to BrandPalette.ALERT_HINT,
        )
        for ((name, color) in cards) {
            val ratio = contrast(BrandPalette.ON_ALERT, color)
            assertTrue("$name: white text $ratio:1", ratio >= 4.5)
        }
    }
}
