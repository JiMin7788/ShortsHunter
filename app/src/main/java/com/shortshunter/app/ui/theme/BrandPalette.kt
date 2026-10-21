package com.shortshunter.app.ui.theme

/**
 * Brand and alert colors as plain ARGB [Int]s (pure tier) for Views drawn outside Compose, i.e. the alert overlay
 * (04 §2 "Alert palette"). The alert palette is identical in light and dark mode because the overlay is drawn over
 * other apps; text on every alert color is [ON_ALERT].
 */
object BrandPalette {
    /** Warning card (countdown). */
    const val ALERT_WARNING: Int = 0xFFB35C00.toInt()

    /** Siren card; alternates with [ALERT_SIREN_FLASH] every 500 ms. */
    const val ALERT_SIREN: Int = 0xFFD32F2F.toInt()

    /** Second siren flash color. */
    const val ALERT_SIREN_FLASH: Int = 0xFF6A0F0F.toInt()

    /** Sleep-window card. */
    const val ALERT_SLEEP: Int = 0xFF1A237E.toInt()

    /** Free-time (allowance) info card. */
    const val ALERT_INFO: Int = 0xFF00695C.toInt()

    /** Steps-unavailable hint card. */
    const val ALERT_HINT: Int = 0xFF424242.toInt()

    /** Brand primary (light `primary`, launcher icon background). */
    const val BRAND_PRIMARY: Int = 0xFF3F51B5.toInt()

    /** Text, progress and outline color on every alert card. */
    const val ON_ALERT: Int = 0xFFFFFFFF.toInt()
}
