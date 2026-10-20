# M02 Agent Report — attempt 1

## Files changed
- `app/src/main/java/com/shortshunter/app/detect/ShortFormRules.kt` — `ShortFormRule`, `ShortFormRules` (YOUTUBE, INSTAGRAM, PROVISIONAL `DEFAULT`)
- `app/src/main/java/com/shortshunter/app/detect/ShortFormClassifier.kt` — `ShortFormClassifier.isShortForm` (iterative bounded DFS, exact-ID match)
- `app/src/test/java/com/shortshunter/app/detect/ShortFormClassifierTest.kt` — 18 tests, fake `UiNode` defined in test file

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 YouTube full-screen marker → true | `ac1_fullScreenYouTubeMarker_true`, `ac1_allYouTubeMarkers_true` | PASS |
| AC2 Instagram full-screen marker → true | `ac2_fullScreenInstagramMarker_true`, `ac2_allInstagramMarkers_true` | PASS |
| AC3 Small shelf (<60% root height) → false | `ac3_smallShortsShelf_false` (58%); boundary `ac3_exactlyThreshold_true` (60% → true, `>=`); `heightTestSkipped_whenRootHeightNonPositive` | PASS |
| AC4 Marker not visible → false | `ac4_markerNotVisible_false` | PASS |
| AC5 Similar/substring ID → false | `ac5_similarButDifferentIds_false` (`reel_shelf_item`, suffix, bare name, case, null) | PASS |
| AC6 Unknown package → false | `ac6_unknownPackageWithYouTubeMarker_false`, `ac6_instagramPackageWithYouTubeMarker_false` | PASS |
| AC7 Bounded work (depth/nodes) → false | `ac7_markerAtMaxDepth_true`, `ac7_markerBelowMaxDepth_false`, `ac7_markerAsLastAllowedNode_true`, `ac7_markerAfterMaxNodes_false`, `ac7_boundedWork_noChildFetchBeyondMaxDepth` | PASS |
| AC8 Custom `rules` honored | `ac8_customRulesHonored` | PASS |
| No node references kept | Code: traversal stacks are locals in `isShortForm`; object has no mutable state | PASS (by inspection) |

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M02 tools/verify/verify.sh all`
- pure: 18/18 tests · android compile: ok
- unverified (androidx/kotlinx): none owned by M02 (only `MainActivity.kt`, not mine)

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Marker IDs are PROVISIONAL — already tracked in CLAUDE_CODE_TODO.md (Data / assets). No new sandbox-blocked items.

## Open questions / assumptions
- Depth semantics: root = depth 0; nodes at depth <= `MAX_DEPTH` (80) are visited, deeper nodes are never fetched. `MAX_NODES` counts every visited node including root (marker as the 3000th node → true, 3001st → false).
- Height threshold uses `>=` (exactly 60% matches).
- Children returned as `null` by `child(i)` are skipped.
- No `recycle()` of nodes in the pure classifier; any AccessibilityNodeInfo lifecycle is M07's adapter concern.

## blocked_by
- none

## contract_change_request
- none

## Attempt 1 follow-up
- Children are now fetched lazily during DFS (same pre-order and visit semantics), so child() calls are at most MAX_NODES. New tests: `childFetchesBoundedByMaxNodes_wideTree` and `childFetchesBoundedByMaxNodes_flatWideRoot`. verify.sh all is green: 20/20 M02 tests, 71/71 tests in the pure tier, android compile ok.
