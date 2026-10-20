package com.shortshunter.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * AC1: the Compose schemes equal the 04 §2 table hex by hex (table copied here on purpose as an independent check),
 * covering every Material 3 color role so none falls back to the baseline purple.
 */
class ColorSchemeTest {

    private fun roles(s: ColorScheme): Map<String, Int> = mapOf(
        "primary" to s.primary.toArgb(),
        "onPrimary" to s.onPrimary.toArgb(),
        "primaryContainer" to s.primaryContainer.toArgb(),
        "onPrimaryContainer" to s.onPrimaryContainer.toArgb(),
        "secondary" to s.secondary.toArgb(),
        "onSecondary" to s.onSecondary.toArgb(),
        "secondaryContainer" to s.secondaryContainer.toArgb(),
        "onSecondaryContainer" to s.onSecondaryContainer.toArgb(),
        "tertiary" to s.tertiary.toArgb(),
        "onTertiary" to s.onTertiary.toArgb(),
        "tertiaryContainer" to s.tertiaryContainer.toArgb(),
        "onTertiaryContainer" to s.onTertiaryContainer.toArgb(),
        "error" to s.error.toArgb(),
        "onError" to s.onError.toArgb(),
        "errorContainer" to s.errorContainer.toArgb(),
        "onErrorContainer" to s.onErrorContainer.toArgb(),
        "background" to s.background.toArgb(),
        "onBackground" to s.onBackground.toArgb(),
        "surface" to s.surface.toArgb(),
        "onSurface" to s.onSurface.toArgb(),
        "surfaceVariant" to s.surfaceVariant.toArgb(),
        "onSurfaceVariant" to s.onSurfaceVariant.toArgb(),
        "surfaceContainer" to s.surfaceContainer.toArgb(),
        "outline" to s.outline.toArgb(),
        "outlineVariant" to s.outlineVariant.toArgb(),
        "surfaceContainerLowest" to s.surfaceContainerLowest.toArgb(),
        "surfaceContainerLow" to s.surfaceContainerLow.toArgb(),
        "surfaceContainerHigh" to s.surfaceContainerHigh.toArgb(),
        "surfaceContainerHighest" to s.surfaceContainerHighest.toArgb(),
        "surfaceBright" to s.surfaceBright.toArgb(),
        "surfaceDim" to s.surfaceDim.toArgb(),
        "inverseSurface" to s.inverseSurface.toArgb(),
        "inverseOnSurface" to s.inverseOnSurface.toArgb(),
        "inversePrimary" to s.inversePrimary.toArgb(),
        "surfaceTint" to s.surfaceTint.toArgb(),
        "scrim" to s.scrim.toArgb(),
    )

    private fun hex(vararg pairs: Pair<String, String>): Map<String, Int> =
        pairs.associate { (k, v) -> k to (0xFF000000L or v.removePrefix("#").toLong(16)).toInt() }

    private fun assertScheme(expected: Map<String, Int>, actual: ColorScheme) {
        val got = roles(actual)
        assertEquals(expected.keys, got.keys)
        expected.forEach { (role, argb) ->
            assertEquals(role, Integer.toHexString(argb), Integer.toHexString(got.getValue(role)))
        }
    }

    @Test
    fun lightScheme_matchesDesignTable() = assertScheme(
        hex(
            "primary" to "#3F51B5", "onPrimary" to "#FFFFFF",
            "primaryContainer" to "#DEE0FF", "onPrimaryContainer" to "#00105C",
            "secondary" to "#2E7D32", "onSecondary" to "#FFFFFF",
            "secondaryContainer" to "#C8E6C9", "onSecondaryContainer" to "#0A3D0E",
            "tertiary" to "#8A5100", "onTertiary" to "#FFFFFF",
            "tertiaryContainer" to "#FFDDB3", "onTertiaryContainer" to "#2C1600",
            "error" to "#BA1A1A", "onError" to "#FFFFFF",
            "errorContainer" to "#FFDAD6", "onErrorContainer" to "#410002",
            "background" to "#FBF8FF", "onBackground" to "#1B1B21",
            "surface" to "#FBF8FF", "onSurface" to "#1B1B21",
            "surfaceVariant" to "#E3E1EC", "onSurfaceVariant" to "#46464F",
            "surfaceContainer" to "#EFEDF4",
            "outline" to "#767680", "outlineVariant" to "#C7C5D0",
            "surfaceContainerLowest" to "#FFFFFF", "surfaceContainerLow" to "#F5F2FA",
            "surfaceContainerHigh" to "#EAE7EF", "surfaceContainerHighest" to "#E4E1E9",
            "surfaceBright" to "#FBF8FF", "surfaceDim" to "#DBD9E0",
            "inverseSurface" to "#303036", "inverseOnSurface" to "#F2EFF7",
            "inversePrimary" to "#BAC3FF", "surfaceTint" to "#3F51B5", "scrim" to "#000000",
        ),
        LightColorScheme,
    )

    @Test
    fun darkScheme_matchesDesignTable() = assertScheme(
        hex(
            "primary" to "#BAC3FF", "onPrimary" to "#08218A",
            "primaryContainer" to "#2A3A9E", "onPrimaryContainer" to "#DEE0FF",
            "secondary" to "#8BD48E", "onSecondary" to "#00390A",
            "secondaryContainer" to "#1B5E20", "onSecondaryContainer" to "#C8E6C9",
            "tertiary" to "#FFB95C", "onTertiary" to "#4A2800",
            "tertiaryContainer" to "#6A3C00", "onTertiaryContainer" to "#FFDDB3",
            "error" to "#FFB4AB", "onError" to "#690005",
            "errorContainer" to "#93000A", "onErrorContainer" to "#FFDAD6",
            "background" to "#121318", "onBackground" to "#E4E1E9",
            "surface" to "#121318", "onSurface" to "#E4E1E9",
            "surfaceVariant" to "#46464F", "onSurfaceVariant" to "#C7C5D0",
            "surfaceContainer" to "#1F1F25",
            "outline" to "#90909A", "outlineVariant" to "#46464F",
            "surfaceContainerLowest" to "#0D0E13", "surfaceContainerLow" to "#1B1B21",
            "surfaceContainerHigh" to "#2A292F", "surfaceContainerHighest" to "#34343A",
            "surfaceBright" to "#39393F", "surfaceDim" to "#121318",
            "inverseSurface" to "#E4E1E9", "inverseOnSurface" to "#303036",
            "inversePrimary" to "#3F51B5", "surfaceTint" to "#BAC3FF", "scrim" to "#000000",
        ),
        DarkColorScheme,
    )

    @Test
    fun brandPrimary_isLightPrimary() {
        assertEquals(BrandPalette.BRAND_PRIMARY, LightColorScheme.primary.toArgb())
    }

    @Test
    fun shapes_are8_16_24() {
        assertEquals(RoundedCornerShape(8.dp), ShortsHunterShapes.small)
        assertEquals(RoundedCornerShape(16.dp), ShortsHunterShapes.medium)
        assertEquals(RoundedCornerShape(24.dp), ShortsHunterShapes.large)
    }
}
