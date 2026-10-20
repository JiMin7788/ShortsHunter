package com.shortshunter.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak

/**
 * [LineBreak.Paragraph] (high-quality strategy, strict CJK rules) with phrase-based word breaking. Declared before
 * [ShortsHunterTypography] on purpose: top-level vals initialize in file order.
 */
internal val BodyLineBreak: LineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)

/**
 * Material 3 default type scale on the system font (04 §3): no bundled or downloaded fonts (P1), CJK falls back to
 * the system fonts. Screens pick roles from `MaterialTheme.typography`, never hard-coded `sp`.
 *
 * U3: every role uses phrase-based word breaking, so Korean and Japanese wrap between words / phrases instead of
 * inside a word (e.g. "사|용하세요"). Body and label roles use [BodyLineBreak], display / headline / title roles the
 * balanced [LineBreak.Heading]. The word-break part works on API 33+ where the platform supports phrase breaking
 * for the text's locale; below that (and for Latin text) only the line-break strategy applies. Sizes are unchanged.
 */
internal val ShortsHunterTypography: Typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.heading(),
        displayMedium = t.displayMedium.heading(),
        displaySmall = t.displaySmall.heading(),
        headlineLarge = t.headlineLarge.heading(),
        headlineMedium = t.headlineMedium.heading(),
        headlineSmall = t.headlineSmall.heading(),
        titleLarge = t.titleLarge.heading(),
        titleMedium = t.titleMedium.heading(),
        titleSmall = t.titleSmall.heading(),
        bodyLarge = t.bodyLarge.body(),
        bodyMedium = t.bodyMedium.body(),
        bodySmall = t.bodySmall.body(),
        labelLarge = t.labelLarge.body(),
        labelMedium = t.labelMedium.body(),
        labelSmall = t.labelSmall.body(),
    )
}

private fun TextStyle.body(): TextStyle = copy(lineBreak = BodyLineBreak)

/** [LineBreak.Heading] = balanced strategy, loose strictness, phrase-based word breaking. */
private fun TextStyle.heading(): TextStyle = copy(lineBreak = LineBreak.Heading)
