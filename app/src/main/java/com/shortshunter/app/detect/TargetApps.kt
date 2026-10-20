package com.shortshunter.app.detect

/*
 * SHARED CONTRACT — owned by Lead. Agents must not edit this file.
 * Pure Kotlin only. Single source of truth for detection target package names (v1, wave 4).
 */

/** Package names of every supported short-form target, grouped by the user-facing toggle that controls them. */
object TargetApps {
    const val YOUTUBE = "com.google.android.youtube"
    const val INSTAGRAM = "com.instagram.android"

    /**
     * D9: TikTok-family apps are short-form end to end, so the whole app counts as "Shorts visible"
     * (no marker IDs needed): global, Asia (trill), Lite, Douyin (CN) and Douyin Lite.
     */
    val TIKTOK: Set<String> = setOf(
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically.go",
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite",
    )
}
