# FIX6 — Shorts in picture-in-picture still counts (device report 2026-10-22)

(Name: "FIX4"/"FIX5" in history = the FINAL_V1 attempt-3 polish rounds FW*/FV*, which had no spec file; this PiP round is FIX6.)

Source: the human on a Galaxy S25+ (Android 16, YouTube Premium): from Shorts, HOME moves the Short into a PiP window
and it keeps playing; ShortsHunter counted that as leaving (FIX2 L-R1), so PiP is a way around the alert.
Human-confirmed bug; the Lead revises D14 (not a D1-D7 / P1-P4 change).

## Lead decisions
- L-P1 (D14 revised): a target window in picture-in-picture is still watched content. Its root **is** inspected
  (it is an enabled target's window, P2 unchanged); if it classifies as short-form → Shorts visible. If it does not
  classify (the app may hide the Shorts UI in PiP) it **keeps the last result**: a Short moved to PiP stays Shorts,
  a long video in PiP stays not-Shorts. Closing the PiP window (it disappears from the list) is leaving.
- L-P3 (FP1 review): that "keeps the last result" applies only when the PiP window's package is the package of the
  window that last classified as Shorts; any other target PiP window counts as another app (YouTube long video in
  PiP + leaving Instagram Reels for the launcher is leaving).
- L-P2: closing a PiP window fires no `TYPE_WINDOW_STATE_CHANGED` from another app (the launcher is already in front),
  so the service also listens to `TYPE_WINDOWS_CHANGED`; while Shorts is visible such an event schedules the
  throttled classification (≤ 1 per 300 ms, trailing). While Shorts is not visible, before settings or with the screen
  off it does nothing (L2 / A6 / A3). `event.packageName` is usually null for this type: it must not be dropped by
  the package check.

## FP1 — M16 (`detect/GoneFilter.kt`, `detect/VisibilityTracker.kt`, `detect/ShortsHunterService.kt`, tests
`detect/GoneFilterTest.kt`, `detect/VisibilityTrackerTest.kt`; re-assigned: `res/xml/accessibility_service_config.xml`)
1. `GoneFilter.onWindows`: application windows of an enabled target in PiP become candidates and are inspected in
   list order like the others. A PiP candidate that classifies → `Classified(true)`. One that does not sets a
   `pipTarget` flag (its `dialogLike` is ignored). Result order after the loop:
   `fullSizeTarget → Classified(false)`, `pipTarget → Keep`, `otherApp → Gone`, `dialogTarget → Keep`,
   `pending && unknownApp → Gone`, else `Keep`. A toggled-off target in PiP stays "another app" (not a candidate).
   KDoc: replace the L-R1 wording ("PiP excluded") with L-P1.
2. `VisibilityTracker.onWindowsChanged()`: L-P2 (gates as `onEvent`; only while `lastVisible`; `scheduleClassify()`;
   does not touch `goneCheckPending`).
3. Service: `TYPE_WINDOWS_CHANGED` → `vis.onWindowsChanged()` before the package-name check; other types unchanged.
4. Config: add `typeWindowsChanged` to `accessibilityEventTypes`; update the XML comment (PiP Short = watching).
5. Tests (replace the L-R1 PiP=Gone tests, keep every other case):
   - PiP Short that classifies over the launcher → `Classified(true)`; PiP window that does not classify over the
     launcher / another app / alone → `Keep`; launcher only (PiP closed) → `Gone`; YouTube PiP (not classifying) +
     Instagram full-screen non-Reels → `Classified(false)`; toggled-off target in PiP + launcher → `Gone`;
     PiP of one target + full-screen Shorts of another → `Classified(true)`.
   - Tracker: scenario "Shorts → HOME with auto-PiP keeps watching (siren path not reset), closing the PiP via a
     windows-changed event → ShortsGone"; scenario "long video PiP stays not visible"; `onWindowsChanged` while not
     visible / screen off / before settings schedules nothing; repeated windows-changed events are throttled.
6. Runtime (human device, after merge): YouTube Premium Short → HOME (PiP) → warning/siren continue; close PiP →
   the warning ends within ~0.5 s (resisted +1); a running siren continues (D1, stop-on-exit off) and watch time
   stops; long video PiP → nothing; PiP tap back to full screen → still Shorts.
7. Accepted edge cases (FP1 report / review): a Short behind a same-app dialog with another target's non-classifying
   PiP on screen counts as leaving (as before FIX6); a reconnect while a non-classifying PiP Short is on screen stays not-visible
   until it classifies or returns to full screen; a PiP Short over another app's full-screen window stays Shorts.

## FP2 — M18 (`docs/release/**`; re-assigned: `onb_a11y_other_apps` in all 5 locales — drop the PiP example): the disclosure / declaration / runtime plan text that says a Short in PiP counts
as leaving (accessibility_declaration.md incl. ko copy, runtime_test_plan.md FIX2-1 + summary line) → L-P1: the
structure of an enabled target's PiP window is read like its other windows; other apps' PiP windows still only type /
package / PiP flag. `a11y_service_description` stays (still accurate).

Gate: `bash tools/verify/local_verify.sh` green. Report: `docs/reports/FP1_report.md`.
