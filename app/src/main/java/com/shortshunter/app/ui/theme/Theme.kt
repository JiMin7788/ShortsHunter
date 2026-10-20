package com.shortshunter.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** 04 §4: small 8 dp (chips), medium 16 dp (cards), large 24 dp (hero card). */
internal val ShortsHunterShapes: Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

/**
 * App theme (D13): the brand color scheme of 04 §2 in light or dark, default typography and the 04 §4 shapes.
 * Dynamic color is intentionally not used. Wrap every screen in it.
 *
 * @param darkTheme dark scheme when true; follows the system setting by default.
 */
@Composable
fun ShortsHunterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = ShortsHunterTypography,
        shapes = ShortsHunterShapes,
        content = content,
    )
}
