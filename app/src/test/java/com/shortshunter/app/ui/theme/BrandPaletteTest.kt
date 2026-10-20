package com.shortshunter.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** AC1/AC3: alert palette equals 04 §2 "Alert palette" (opaque ARGB). */
class BrandPaletteTest {

    private fun argb(hex: String): Int = (0xFF000000L or hex.removePrefix("#").toLong(16)).toInt()

    @Test
    fun alertPalette_matchesDesignTable() {
        assertEquals(argb("#E68A00"), BrandPalette.ALERT_WARNING)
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
}
