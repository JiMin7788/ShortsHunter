package com.shortshunter.app.detect

/**
 * Per-package rule for recognizing a full-screen short-form player.
 *
 * @property markerIds full resource view IDs (exact match) that identify the short-form player container.
 * @property minHeightFraction minimum node height as a fraction of the root height for a marker to count.
 */
data class ShortFormRule(val markerIds: Set<String>, val minHeightFraction: Float = 0.6f)

/** Built-in classifier rules keyed by target package name. */
object ShortFormRules {
    const val YOUTUBE = "com.google.android.youtube"
    const val INSTAGRAM = "com.instagram.android"

    // PROVISIONAL: confirm via debug dumps
    /** Default rules for YouTube Shorts and Instagram Reels. */
    val DEFAULT: Map<String, ShortFormRule> = mapOf(
        YOUTUBE to ShortFormRule(
            setOf(
                "$YOUTUBE:id/reel_recycler",
                "$YOUTUBE:id/reel_player_page_container",
                "$YOUTUBE:id/reel_watch_player",
            )
        ),
        INSTAGRAM to ShortFormRule(
            setOf(
                "$INSTAGRAM:id/clips_viewer_view_pager",
                "$INSTAGRAM:id/clips_viewer_container",
                "$INSTAGRAM:id/clips_video_container",
            )
        ),
    )
}
