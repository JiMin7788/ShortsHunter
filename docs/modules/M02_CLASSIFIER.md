# M02 — Short-form screen classifier (pure tier)

## Goal
Decide from a `UiNode` tree whether the foreground screen is YouTube Shorts or Instagram Reels.

## Owned files
- `detect/ShortFormRules.kt`, `detect/ShortFormClassifier.kt`
- test `detect/ShortFormClassifierTest.kt`

## Inputs (read-only)
`detect/UiNode.kt` (contract).

## API (exact)
```kotlin
data class ShortFormRule(val markerIds: Set<String>, val minHeightFraction: Float = 0.6f)
object ShortFormRules {
    const val YOUTUBE = "com.google.android.youtube"
    const val INSTAGRAM = "com.instagram.android"
    val DEFAULT: Map<String, ShortFormRule>
}
object ShortFormClassifier {
    const val MAX_NODES = 3000
    const val MAX_DEPTH = 80
    fun isShortForm(packageName: String, root: UiNode, rules: Map<String, ShortFormRule> = ShortFormRules.DEFAULT): Boolean
}
```

## Behavior
- No rule for `packageName` → false.
- DFS (iterative or recursive) from root, stop after `MAX_NODES` visited or below `MAX_DEPTH` → return false if no match by then.
- Match = `node.viewId` **exactly equal** to one of `markerIds` AND `node.isVisibleToUser` AND
  `node.bounds.height >= minHeightFraction * root.bounds.height` (skip the height test if `root.bounds.height <= 0`).
- First match → true (early exit).
- Must not keep references to nodes after returning.

## PROVISIONAL marker IDs (to be confirmed with real dumps — see CLAUDE_CODE_TODO)
Put a `// PROVISIONAL: confirm via debug dumps` comment above `DEFAULT`.
- YouTube: `com.google.android.youtube:id/reel_recycler`, `…:id/reel_player_page_container`, `…:id/reel_watch_player`
- Instagram: `com.instagram.android:id/clips_viewer_view_pager`, `…:id/clips_viewer_container`, `…:id/clips_video_container`

## Acceptance criteria
- AC1 Full-screen YouTube marker visible → true.
- AC2 Full-screen Instagram marker visible → true.
- AC3 Home feed with a small Shorts shelf whose node uses a marker ID but height < 60% of root → false.
- AC4 Marker present but `isVisibleToUser=false` → false.
- AC5 Similar-but-different ID (`reel_shelf_item`, substring match) → false.
- AC6 Unknown package with a YouTube marker → false.
- AC7 Marker deeper than `MAX_DEPTH`, or after `MAX_NODES` nodes → false (bounded work).
- AC8 Custom `rules` parameter is honored.
- All ACs covered by unit tests using a fake `UiNode` defined in the test file.

## Out of scope
Android adapter (M07), throttling (M07).
