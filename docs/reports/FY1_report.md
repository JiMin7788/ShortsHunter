# FY1 Agent Report — attempt 1

Branch: `fix2/FY1` · Source: `docs/modules/FIX2_RUNTIME.md` (Lead decisions L-R1..L-R4, section FY1),
`docs/reports/RUNTIME_EMULATOR_report.md` §3 (YouTube IDs), §4 B1, B3, B4 · Rules kept: P1-P4, E1-E6, D1-D13, FIX1

## Files changed
- `res/xml/accessibility_service_config.xml` — `flagRetrieveInteractiveWindows` added (Lead re-assignment) + comment
  line.
- `detect/GoneFilter.kt` — new pure types `WindowSnapshot` (type / package / PiP), `TargetWindow` (classifier
  result + dialog-like), `ScreenDecision` (Keep / Gone / Classified); new pure `onWindows(...)` (L-R3 decision over the
  window list), `isDialogLike(window, screen)` (L-R2), `fromActiveRoot(...)` (fallback as a `ScreenDecision`);
  `pendingAfter` (L1) now takes a `ScreenDecision` (the `RootDecision` overload is replaced; `onActiveRoot` unchanged).
- `detect/VisibilityTracker.kt` — `ActiveWindowPort` → `ScreenPort` (`readWindows` + `readActiveRoot` fallback);
  classification = window list first, active root when the list is empty; first `onSettings` schedules one
  classification (L-R4). RECHECK / GONE_NOW / IGNORE, L1 re-check flag, throttle, dedup, checkpoint, screen-off guard
  and settings gate unchanged.
- `detect/ShortsHunterService.kt` — `readWindows()` on `getWindows()`: type + PiP flag of every window, root package
  of application windows only; the tree of a window is walked only when `onWindows` inspects it (enabled,
  non-PiP application windows); every root and every `AccessibilityWindowInfo` recycled (< API 33); screen size
  for `isDialogLike` from window metrics (API 30+) or display metrics. `readActiveRoot()` = the old path.
- `detect/ShortFormRules.kt` — comment only: YouTube markers confirmed (runtime report §3, YouTube 20.10.41),
  PROVISIONAL kept for Instagram.
- Tests: `detect/GoneFilterTest.kt` (+18), `detect/VisibilityTrackerTest.kt` (+7, fake moved to `ScreenPort`).
- `CLAUDE_CODE_TODO.md` — 4 device rows appended (Runtime checks).

## Decision rule (`GoneFilter.onWindows`, windows top first, non-empty)
Candidates = application windows of an enabled target, not in PiP; `inspect` is called only for them, in order:
1. a candidate classifies → `Classified(true)`;
2. a full-size candidate does not classify (YouTube home, watch page) → `Classified(false)`;
3. an application window of another app (launcher, other app, toggled-off target, **a target in PiP**) → `Gone`;
4. only dialog-like candidates left → `Keep` (same-app dialog over Shorts);
5. nothing informative → `Keep`; `Gone` only with a pending re-check **and** an application window with an unreadable
   package in the list (the transient switch of L1). System / keyboard / overlay windows and SYSTEM_UI / own / IME app
   windows alone (expanded shade, power menu) stay `Keep` (review follow-up, issue 2).
Empty list → `GoneFilter.onActiveRoot` on `rootInActiveWindow` as before.

## Issue / AC → change → test
| Item | Change | Test / evidence | Status |
|---|---|---|---|
| B1 / L-R1 PiP is not watching | PiP target windows are never candidates and count as "another app" | `GoneFilterTest.windows_pipShortsOverLauncher_isGone_pipNeverInspected_LR1`, `windows_pipShortsOverAnotherApp_orAlone_isGone`, `windows_pipOfOneTarget_fullScreenShortsOfAnother_isVisible`; `VisibilityTrackerTest.scenario_b1_homeWhileYouTubeAutoPips_isLeaving_resistedCounted_pipEventsDoNotReturn` (real controller + StatsTracker: Idle, warning timer cancelled, resisted +1, PiP events do not bring it back, full screen again → warning) | done (runtime row) |
| B3 / L-R2 same-app dialog | rule 1 when the Shorts window is still listed; rule 4 when a modal dialog hides it | `windows_sameAppModalDialogOverShorts_onlyTheDialogReported_keepsTheLastResult_LR2`, `windows_sameAppNonModalDialogOverShorts_shortsWindowStillReported_isVisible`, `windows_sameAppDialogOverNonShortsScreen_isNotVisible`, `windows_sameAppDialog_withAnotherAppOnScreen_isGone`, `isDialogLike_onlyWhenNarrowerAndShorterThanTheScreen` (B3 picker bounds, split-screen halves, thresholds); `VisibilityTrackerTest.scenario_b3_sameAppDialogOverShorts_warningContinues_notResisted` | done (runtime row) |
| L-R3 window list, multiple windows, other windows | `onWindows` + service `readWindows` | `windows_fullScreenShorts_isVisible`, `windows_targetScreenWithoutShorts_isClassifiedNotVisible`, `windows_chatHeadOverShorts_isVisible_chatHeadNotInspected`, `windows_otherAppsDialogOverShorts_modalIsGone_nonModalKeepsShorts`, `windows_splitScreen_…`, `windows_twoTargets_…stopsAtTheFirstShorts`, `windows_toggledOffTargetInFront_isGone_notInspected`, `windows_onlySystemUiOwnAppKeyboardOrUnknown_…`; `VisibilityTrackerTest.windowList_chatHeadOverShorts_recheckKeepsShorts` | done |
| L-R3 empty list → `rootInActiveWindow` | tracker falls back when `readWindows` sees an empty list | `VisibilityTrackerTest.windowList_isUsedWhenReported_activeRootOnlyWhenTheListIsEmpty`; all earlier tracker tests now run through the fallback (empty fake list) unchanged; `GoneFilterTest.windows_emptyList_hasNoInformation`, `fromActiveRoot_mapsDecisions_classifiesOnlyTheTargetRoot` | done |
| L1 / RECHECK consistency | `pendingAfter(ScreenDecision…)` same rule (immediate clears only on Gone; follow-up always clears) | `pendingAfterClassification_immediate_clearsOnlyOnGone`, `pendingAfterClassification_followUp_alwaysClears`, the existing `recheck_*` sequences (now via `fromActiveRoot`) | done |
| B4 / L-R4 classify once settings are loaded | first `onSettings` → `scheduleClassify()` (screen on only) | `VisibilityTrackerTest.b4_firstSettingsLoad_classifiesOnce_shortAlreadyOnScreenIsDetected`, `b4_screenOffAtConnect_noInitialClassification`, `scenario_b4_reconnectWhileAShortIsPlaying_warnsWithoutAnyEvent`; `a6_beforeSettingsLoad_everyEventIsIgnored` updated (the initial classification sees a toggled-off app → nothing) | done (runtime row) |
| `flagRetrieveInteractiveWindows` | config flag + comment | merged manifest / build (code review) | done |
| ShortFormRules note | YouTube PROVISIONAL dropped with the §3 citation, Instagram kept | code review | done |
| P2 | snapshots carry type / package / PiP only; only application windows' roots are fetched (for the package); trees walked only for inspected (enabled, non-PiP, application) windows; nothing stored | `GoneFilterTest` `inspect` fake throws for any other window ("must not be inspected (P2)") | done |
| Node recycling | each fetched window root + each `AccessibilityWindowInfo` recycled in `finally` (< API 33) | code review (android tier) | done |

## Verify
- `bash tools/verify/local_verify.sh` → `== unit tests: 386/386 passed, 0 failures, 0 errors, 0 skipped` (was 361; +25),
  `== lint: 0 errors, 7 warnings` (the 7 version notices), `== kotlin warnings: 0`, `BUILD SUCCESSFUL`
- `bash tools/verify/local_verify.sh assembleRelease lintRelease` → BUILD SUCCESSFUL, release lint 0 errors / 7 warnings
- `python tools/verify/l10n_check.py --strict-identical` → 160 keys, 0 errors, 0 warnings (no strings changed)

## Hard rules
P1 no network, no new permission (the flag needs none). P2 see table. P3 no performAction / gestures / global actions.
P4 / E1 / E2 unchanged (screen-off guard, call handling, alert stop paths untouched). FIX1 guarantees (settings gate,
re-arm on ScreenOff, checkpoint, teardown) unchanged — all earlier tests pass.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1 — FY4)
- YouTube Shorts warning → HOME with auto-PiP → warning cancels, resisted +1; PiP over the launcher never alerts;
  PiP back to full screen → warning.
- Signed out: comments → comment box → account-picker dialog → the warning keeps counting (no reset, resisted
  unchanged); dialog closed → same countdown.
- Playing Short, service disabled and re-enabled (or `uiautomator dump`) → warning within ~1 s without a swipe.
- Window-list regression: shade / keyboard / chat head do not cancel; home / other app / Recents / ShortsHunter do;
  split screen with Shorts → warning.

## Open questions / assumptions
- **L-R2 vs L-R3 as written:** `getWindows()` reports only the modal dialog when one is shown (its documented
  behaviour: "if there is a modal dialog shown … only the modal window will be reported"). The B3 account picker is
  a centered modal dialog (screenshot `c6_y9_keyboard.png`), so the strict L-R3 rule ("some listed window classifies")
  would still cancel the warning there. I added rule 4: a target app's window that is smaller than the screen in
  both directions (`isDialogLike`, < 0.9 of width and height) and does not classify is "no information" (keeps the
  last result), unless another app's window is on screen. Full-screen dialog windows (e.g. a full-window bottom-sheet
  dialog) are not covered and still count as a non-Shorts screen; runtime row asks to check one.
- PiP target windows count as "another app" (rule 3), so a PiP Short alone on screen (no launcher reported) is also
  Gone, as L-R1 says.
- Our own app window stays neutral in the window path (as in `onActiveRoot`); opening ShortsHunter is still decided
  by the event path (GONE_NOW).
- Each classification now costs one `getWindows()` plus one root fetch per application window (usually 1-3), still
  throttled to ≤ 1 per 300 ms; checked on device by the regression row.
- Not added: `typeWindowsChanged` events (a PiP transition is caught by the launcher's window event / YouTube's own
  events today); add only if the runtime row shows a gap.
- TODO hygiene for the Lead: the FX1 runtime rows landed under "## Release (human, accounts)" in the merge; I left
  them (append-only) and appended FY1 rows under "Runtime checks".

## Review follow-up (FY1_verdict.json, PASS with minors)
| Issue | Resolution | Test |
|---|---|---|
| 1 L-R1 "non-full-screen floating window" | Lead reworded L-R1 to "PiP only": a Short in a freeform window / Samsung pop-up view counts as watching (rule 1 ignores size). **Documented limitation:** in desktop windowing with no other app's window listed, going from Shorts to YouTube home inside a dialog-sized window hits rule 4 (Keep), so the warning keeps running on a non-Shorts screen | `windows_dialogSizedWindowThatClassifies_isWatching` |
| 2 rule 5 regressed the shade exemption | Gone-when-pending only if an application window with `pkg == null` is listed; system/IME/overlay/neutral-only lists → Keep | `windows_onlySystemUiOwnAppOrKeyboard_isKeep_evenWithAPendingCheck`, `windows_onlySystemWindows_withAPendingCheck_isKeep`, `windows_appWindowWithUnreadablePackage_isGoneOnlyWhenACheckIsPending`, `windows_emptyList_hasNoInformation` (now Keep both ways) |
| 3 disclosure wording | goes to M18 / Lead (not FY1 files) | — |
| 4 prefetch of other apps' roots | API 33+: `getRoot(0)` (no prefetch) via `rootForPackage()`; `w.root` below 33; P2 note in `readWindows` KDoc (below 33 the framework's transient prefetch is unused and not stored) | code review (android tier); lint 0 errors |
| 5 B3 runtime row | row rewritten: account picker, Shorts three-dot menu, YouTube share panel / system share sheet, signed-in comment composer, each with the expected result under the accepted rule and a "separate window?" check | `CLAUDE_CODE_TODO.md` |
| 6 test gaps + comment | added exactly 0.9 of the height, landscape dialog (840x394 in 2400x1080), dialog-sized window that classifies, system windows + pending; toast comment reworded to "a small target window (a popup)" | `isDialogLike_onlyWhenNarrowerAndShorterThanTheScreen`, tests above |

Verify after the follow-up: `bash tools/verify/local_verify.sh testDebugUnitTest assembleDebug assembleRelease lintDebug`
→ 389/389 tests, lint 0 errors / 7 warnings, 0 Kotlin warnings, BUILD SUCCESSFUL.

## blocked_by
- none

## contract_change_request
- none
