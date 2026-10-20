package com.shortshunter.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import org.junit.Assert.assertEquals
import org.junit.Test

/** U3: phrase-based word breaking on every role (Korean / Japanese wrap between words); 04 §3 sizes unchanged. */
class TypographyTest {

    private fun roles(t: Typography): Map<String, TextStyle> = mapOf(
        "displayLarge" to t.displayLarge, "displayMedium" to t.displayMedium, "displaySmall" to t.displaySmall,
        "headlineLarge" to t.headlineLarge, "headlineMedium" to t.headlineMedium, "headlineSmall" to t.headlineSmall,
        "titleLarge" to t.titleLarge, "titleMedium" to t.titleMedium, "titleSmall" to t.titleSmall,
        "bodyLarge" to t.bodyLarge, "bodyMedium" to t.bodyMedium, "bodySmall" to t.bodySmall,
        "labelLarge" to t.labelLarge, "labelMedium" to t.labelMedium, "labelSmall" to t.labelSmall,
    )

    @Test
    fun everyRole_breaksByPhrase() {
        for ((name, style) in roles(ShortsHunterTypography)) {
            assertEquals(name, LineBreak.WordBreak.Phrase, style.lineBreak.wordBreak)
        }
    }

    @Test
    fun bodyAndLabelRoles_useParagraphRules_headingRolesTheHeadingPreset() {
        val t = ShortsHunterTypography
        for (style in listOf(t.bodyLarge, t.bodyMedium, t.bodySmall, t.labelLarge, t.labelMedium, t.labelSmall)) {
            assertEquals(LineBreak.Strategy.HighQuality, style.lineBreak.strategy)
            assertEquals(LineBreak.Strictness.Strict, style.lineBreak.strictness)
        }
        for (style in listOf(t.displayLarge, t.headlineMedium, t.titleLarge, t.titleMedium, t.titleSmall)) {
            assertEquals(LineBreak.Heading, style.lineBreak)
        }
    }

    @Test
    fun onlyLineBreakingChanged_againstTheMaterialDefaults() {
        val defaults = roles(Typography())
        for ((name, style) in roles(ShortsHunterTypography)) {
            assertEquals(name, defaults.getValue(name), style.copy(lineBreak = defaults.getValue(name).lineBreak))
        }
    }
}
