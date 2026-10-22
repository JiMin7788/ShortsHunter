# FP1 Agent Report — attempt 1 (+ Lead decision L-P3 added before merge)

Branch: `fix4/FP1` · Source: `docs/modules/FIX6_PIP.md` §FP1, Lead decisions L-P1 (D14 revised) / L-P2 / L-P3 (added by the Lead after the attempt-1 review) ·
Goals served: G1 (detection correctness) · Rules kept: P1-P4, D1, A3, A6, L1, L2, L-R2, L-R3, L-R4

## Problem
On a Galaxy S25+ with YouTube Premium, pressing HOME on Shorts moves the Short into a picture-in-picture window and it
keeps playing. FIX2 L-R1 never inspected PiP windows, so the launcher behind the PiP made the window list say "Gone".
That turned PiP into a way around the alert.

## L-P3 (added after review)
Reviewer case: a long YouTube video plays in PiP over full-screen Instagram Reels, then the user presses HOME. The
window list is [YouTube PiP, launcher], and under L-P1 alone the result was Keep, so the siren started with no
short-form content on screen. With L-P3, a target PiP window that does not classify keeps the last result **only**
when its package is the package of the window that last classified as Shorts. Any other target's PiP that does not
classify counts as another app, which gives Gone.
- `ScreenDecision.Classified` gets a second field, `shortsPkg: String? = null`: the package of the window that
  classified as short-form. It is set only together with `shortsVisible = true`. The window list sets it to the
  classifying window's package, and the active-root fallback (`fromActiveRoot`) sets it to the root's package.
- `GoneFilter.onWindows` gets a new `shortsPkg` parameter. A non-classifying PiP candidate keeps only when
  `pkg == shortsPkg`, and otherwise sets `otherApp`. It is still inspected, so a PiP of another package that does
  classify is still `Classified(true, pkg)`. With null (Shorts not visible) no PiP keeps.
- `VisibilityTracker.shortsPkg` (read-only from outside) is set from each classification:
  - `Classified(true, pkg)` sets it to `pkg`.
  - Keep leaves it unchanged.
  - Gone, `Classified(false)`, GONE_NOW (MainActivity), screen off and `reset()` clear it.
  The first-classification check (FZ5) no longer compares with `Classified(true)` by equality. It now reads
  `(decision as? Classified)?.shortsVisible == true`, so the new field cannot break it.
- The reconnect edge case stays as accepted (open question 2 below): after a reconnect `shortsPkg` is null, so a PiP
  window that does not classify gives Gone, which leaves nothing visible.

## Files changed
- `detect/GoneFilter.kt` — `onWindows` (+ `shortsPkg` parameter, L-P3): an enabled target's application window in
  PiP is now a candidate and is inspected in list order like the others. A PiP candidate that classifies → `Classified(true)`. One that does not
  classify sets `pipTarget` when its package is `shortsPkg`, and `otherApp` when it is not (L-P3). Its `dialogLike` is
  ignored either way. Order after the loop: `fullSizeTarget → Classified(false)`,
  `pipTarget → Keep`, `otherApp → Gone`, `dialogTarget → Keep`, `pending && unknownApp → Gone`, else `Keep`.
  A toggled-off target in PiP is still "another app" and is not inspected. The KDoc now cites L-P1; the L-R1 wording
  ("PiP excluded") is gone.
- `detect/VisibilityTracker.kt` — `shortsPkg` bookkeeping, passed to `onWindows` (L-P3), plus a new
  `onWindowsChanged()` (L-P2). It uses the same gates as `onEvent` (A6 settings
  not loaded, A3 screen off) and acts only while `lastVisible`. It calls `scheduleClassify()` (the shared throttle,
  ≤ 1 per 300 ms, trailing) and never touches `goneCheckPending`. The class KDoc is updated.
- `detect/ShortsHunterService.kt` — `TYPE_WINDOWS_CHANGED` → `vis.onWindowsChanged()` and return. This runs before
  the `event.packageName` null check, so the event is not dropped. Other event types are unchanged.
- `res/xml/accessibility_service_config.xml` — `typeWindowsChanged` added to `accessibilityEventTypes`. The comment
  now says a PiP Short is still watching (L-P1) and explains why windows-changed events are needed (L-P2).
- `detect/GoneFilterTest.kt` — the 2 L-R1 tests (PiP = Gone) are replaced by 6 L-P1/L-P3 tests, and
  `windows_pipOfOneTarget_fullScreenShortsOfAnother_isVisible` now inspects the PiP window first. Every
  `Classified(true)` assertion now also checks the classifying package. One comment in
  `windows_dialogSizedWindowThatClassifies_isWatching` is updated.
- `detect/VisibilityTrackerTest.kt` — `scenario_b1_…` is rewritten for the new behaviour, plus 6 new tests (2 of them
  for L-P3).
- `docs/reports/FP1_report.md` — this report.

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| 1. A PiP Short that classifies over the launcher → `Classified(true, youtube)`; the PiP window is inspected | `GoneFilterTest.windows_pipShortsThatClassifiesOverLauncher_isVisible_LP1` (pending true / false) | PASS |
| 1. A PiP window of the Shorts package that does not classify, over the launcher / another app / alone → `Keep`; `dialogLike` ignored | `windows_pipOfTheShortsPackageThatDoesNotClassify_overLauncherOrAnotherAppOrAlone_keepsTheLastResult_LP1` (also covers a PiP reported with `dialogLike = false` → Keep, not `Classified(false)`) | PASS |
| L-P3: a PiP of another package that does not classify counts as another app (reviewer case [YouTube PiP, launcher] with Instagram as the Shorts package → Gone; `shortsPkg` null → Gone); a PiP of another package that classifies → `Classified(true, youtube)` | `windows_pipOfAnotherPackageThatDoesNotClassify_countsAsAnotherApp_LP3` | PASS |
| L-P3 tracker: long YouTube video in PiP + Instagram Reels → HOME → ShortsGone (Idle, resisted +1, no siren); later PiP events start nothing | `VisibilityTrackerTest.scenario_longVideoPipOfAnotherApp_leavingReelsForTheLauncher_isGone_LP3` | PASS |
| L-P3 tracker: `shortsPkg` is set by a Short (window list and active-root fallback) and cleared by not-Shorts, Gone, screen off, opening MainActivity (GONE_NOW) and reset | `shortsPkg_setByAShort_windowListOrActiveRoot_clearedByNotShortsGoneScreenOffMainActivityAndReset_LP3` | PASS |
| L-P3: a YouTube Short moved to PiP still keeps (`shortsPkg` = youtube) | `scenario_b1_…_LP1` (checks `shortsPkg`) | PASS |
| 1. Launcher only (PiP closed) → `Gone` | `windows_pipClosed_onlyTheLauncherLeft_isGone_LP1` | PASS |
| 1. YouTube PiP (not classifying) + Instagram full-screen non-Reels → `Classified(false)` | `windows_pipOfOneTargetNotClassifying_fullScreenNonShortsOfAnother_isNotVisible_LP1` | PASS |
| 1. Toggled-off target in PiP + launcher → `Gone`, not inspected (even when it was the Shorts package) | `windows_toggledOffTargetInPip_overLauncher_isGone_notInspected_LP1` (`shortsPkg` null / youtube) | PASS |
| 1. PiP of one target + full-screen Shorts of another → `Classified(true)` | `windows_pipOfOneTarget_fullScreenShortsOfAnother_isVisible` (inspects 0 then 1) | PASS |
| 1. All other `onWindows` cases unchanged (L-R2 dialogs, chat heads, split screen, unknown package, shade) | the existing `windows_*` tests, all unchanged and green | PASS |
| 2. Tracker: Shorts → HOME with auto-PiP keeps watching. The warning deadline is unchanged, nothing counts as resisted, and the siren still starts. Closing the PiP via a windows-changed event → ShortsGone | `VisibilityTrackerTest.scenario_b1_homeWhileYouTubeAutoPips_keepsWatching_sirenNotReset_closingThePipIsLeaving_LP1` (real controller). The siren keeps going after ShortsGone because of D1 (`stopSirenOnExit` off) | PASS |
| 2. Closing the PiP during the warning → Idle, resisted +1 | `scenario_pipShortClosedDuringTheWarning_isLeaving_resistedCounted_LP2` | PASS |
| 2. A long video in PiP stays not visible | `scenario_longVideoInPip_staysNotVisible_LP1` | PASS |
| 2. `onWindowsChanged` schedules nothing before settings load, while Shorts is not visible, or with the screen off | `windowsChanged_beforeSettings_screenOff_orNotVisible_schedulesNothing` | PASS |
| 2. Repeated windows-changed events are throttled; `goneCheckPending` is neither set nor cleared | `windowsChanged_whileVisible_throttledToOneClassification_goneCheckPendingUntouched` | PASS |
| 3. Service: `TYPE_WINDOWS_CHANGED` → `onWindowsChanged()` before the package check; other types unchanged | code review (`ShortsHunterService.onAccessibilityEvent`, android tier, no unit test); runtime row below | runtime-only |
| 4. Config: `typeWindowsChanged` added, comment updated | `accessibility_service_config.xml`; assembleDebug + lint green | PASS (build) / runtime-only (delivery) |
| 6. Device check (YouTube Premium Short → HOME → PiP …) | runtime row below | runtime-only |

## Verify
- command: `bash tools/verify/local_verify.sh` (worktree `C:\dev\ShortsHunter-wt\fp1`)
- `== unit tests: 438/438 passed, 0 failures, 0 errors, 0 skipped` (attempt 1 had 435; L-P3 added 3)
- `== lint: 0 errors, 7 warnings` (warning count unchanged; none in touched files)
- `== kotlin warnings: 0`
- `BUILD SUCCESSFUL`

## Hard rules
- P1: no network, nothing stored.
- P2: only enabled target windows are inspected (PiP windows included, as the Lead's D14 revision allows). Other
  apps' windows are still read for type / package / PiP flag only. Windows-changed events read no content: they only
  schedule the existing classification.
- P3: no `performAction`, no gestures, no global actions.
- P4: screen off still clears visibility, and `onWindowsChanged` does nothing while the screen is off. The call path
  is untouched.

## Design system / Localization checklists
- n/a: no UI and no strings changed.

## Unverified / runtime-only
- The service wiring and the delivery of `TYPE_WINDOWS_CHANGED` with this config need a device. I did **not** edit
  `CLAUDE_CODE_TODO.md` because it is outside my file list for this task. Please add the row below. The existing FY1
  row "B1 / L-R1 Shorts in picture-in-picture" (line 60) expects the opposite behaviour and should be retired or
  replaced by it.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- FP1 / L-P1 + L-P2 + L-P3 (Galaxy S25+, YouTube Premium): open Shorts → warning → press HOME (auto-PiP over the launcher)
  → the warning card stays and the siren starts on schedule. Close the PiP (✕ or drag away) during the warning → the
  card is gone within about 0.5 s and resisted goes up by 1. Close it during the siren → the siren continues (D1)
  and the watch time stops counting. A long video in PiP → no warning. Tap a PiP Short back to full screen → still
  Shorts, nothing restarts. L-P3: play a long YouTube video in PiP, open Instagram Reels full screen (warning), press
  HOME → the warning card is gone, no siren. Look in `ShortsHunterService.kt` (`onAccessibilityEvent`) and
  `accessibility_service_config.xml`.

## Open questions / assumptions
1. Spec item 6 says "close PiP → stops within ~0.5 s". Under D1 (`stopSirenOnExit` off by default) a running siren
   does **not** stop on ShortsGone: only the warning stops, or the siren when the user turned on stop-on-exit. I
   assumed D1 still holds and tested it that way (the b1 scenario asserts the siren continues after ShortsGone).
2. (Accepted by the Lead, unchanged under L-P3.) L-P1 "keeps the last result" also applies with no history. If the service (re)connects while a Short is already
   in a PiP window that does not classify, the L-R4 initial classification returns Keep, so nothing is detected until
   the window classifies or returns to full screen. Under L-P3 the result is Gone instead of Keep (`shortsPkg` is
   null after a reconnect), and the outcome is the same: nothing visible.
3. A PiP Short floating over another app's full-screen window is Keep (still Shorts) when its package is the one
   that last classified. L-P1 says PiP counts as watched content whatever is behind it, so this is intended.
4. `TYPE_WINDOWS_CHANGED` also fires when our own overlay appears or disappears. That only adds one throttled
   classification, which sees the same Shorts window, so there is no change and no dispatch.

## blocked_by
- none

## contract_change_request
- none
