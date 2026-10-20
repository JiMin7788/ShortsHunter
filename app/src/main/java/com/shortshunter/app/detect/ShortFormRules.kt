package com.shortshunter.app.detect

/**
 * Per-package rule for recognizing a full-screen short-form player.
 *
 * @property markerIds full resource view IDs (exact match) that identify the short-form player container.
 * @property minHeightFraction minimum node height as a fraction of the root height for a marker to count.
 */
data class ShortFormRule(
    val markerIds: Set<String>,
    val minHeightFraction: Float = 0.6f,
    /** D9: every screen of the package counts as short-form (no marker search). */
    val wholeApp: Boolean = false,
)

/** Built-in classifier rules keyed by target package name. */
object ShortFormRules {
    const val YOUTUBE = TargetApps.YOUTUBE
    const val INSTAGRAM = TargetApps.INSTAGRAM

    /** D9: shared rule for every TikTok-family package; the whole app counts, no marker IDs. */
    private val WHOLE_APP = ShortFormRule(emptySet(), wholeApp = true)

    // PROVISIONAL: confirm via debug dumps (YouTube / Instagram marker IDs; TikTok needs none, D9)
    /** Default rules: YouTube Shorts and Instagram Reels by marker ID, plus every [TargetApps.TIKTOK] package whole. */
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
    ) + TargetApps.TIKTOK.associateWith { WHOLE_APP }
}
