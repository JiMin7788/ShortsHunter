# FX2 Agent Report — attempt 1 (FIX1: effects + components)

Branch: `fix1/FX2` (main merged at `ec1f5e0`) · Spec: `docs/modules/FIX1_FINAL_V1.md` §FX2 + Lead decisions
(L-A2, L-B1) · Issues: FINAL_V1 A2, A5, A8, A9, A10, B1 (overlay part)

## Issue → change → test
| Issue | Change | Evidence |
|---|---|---|
| A2 major (alarm volume lost on process death) | `effects/AlarmVolumeGuard.kt` (Lead API kept: `acquire` / `release` / `restorePending`) now delegates to pure `AlarmBaseline` over `BaselineStore` (SharedPreferences `alarm_guard`, synchronous `edit(commit = true)`) and `AlarmStream` (STREAM_ALARM). First holder persists the baseline **before** the volume is raised; a baseline left by a dead process wins over the current (raised) volume; the baseline is also kept in memory so a failed write still restores; last holder restores + clears; `restorePending` repairs while nothing holds it. `SirenPlayer` holds the guard (acquire before the first `setStreamVolume`, exactly one release on `stop()` or start failure, `holdsBaseline` flag) instead of its own `savedAlarmVolume`. The `restorePending` call sites are FX1 (`onServiceConnected`) and FX3 (`MainActivity.onCreate`); without them the next siren's `acquire` still repairs. | `AlarmVolumeGuardTest`: `singleHolder_persistsBaselineBeforeRaising_restoresAndClearsOnRelease`, `processDeathWhileHolding_restorePendingOnNextStartRepairsAndClears`, `processDeath_thenSirenBeforeRestorePending_persistedBaselineWinsOverCurrentVolume`, `restorePending_isSkippedWhileHeld`, `restorePending_withNothingPending_leavesTheVolumeAlone`, `releaseWithoutAcquire_andExtraRelease_areNoOps`, `failedPersist_stillRestoresFromMemory`, `newSirenAfterFullRelease_takesTheCurrentVolumeAsTheNewBaseline`; runtime row (force stop) |
| A8 minor (preview + service overwrite each other's baseline) | Both `SirenPlayer` instances (service, `AlertPreview`) share the process-wide guard: baseline from the first holder, restore at the last release. | `previewThenServiceSiren_overlapping_restoresTheUsersVolumeOnlyAtTheLastRelease`, `serviceSirenThenPreview_releasedInStartOrder_restoresTheUsersVolume`; runtime row (split screen) |
| D6 (unchanged behavior, now tested) | Volume formula extracted to pure `sirenAlarmVolume(maxAlarm, volume)`. | `sirenAlarmVolume_isRoundedShareOfMax_atLeastOne` |
| A5 minor (flash reset per step) | `OverlayPresenter` remembers the shown model (`shown`, cleared on `hide`). Pure `keepsSirenFlash(previous, next)`: on Siren → Siren only the countdown / auto-hide / re-place callbacks are removed, the card color, title and running `flashTick` are left alone; body, progress and emergency button still update. Entering the siren renders from scratch and posts the flash. Class KDoc updated. | `OverlayPresenterTest.sirenToSirenUpdate_keepsTheRunningFlash`, `enteringTheSiren_startsTheFlashFromScratch`; runtime row (walk during a siren) |
| A9 minor (preview plays over a heads-up call) | `AlertPreview` gets an internal `AudioModePort` (real: `AudioModeWatcher`). `play()` does nothing while the mode is a call mode; while playing it watches the mode (API 31+ `addOnModeChangedListener` on the main executor) and stops when the mode leaves NORMAL; the listener is removed on every stop / auto-stop. Below API 31 the mode is checked on `play()` only (3 s preview). Rule `isCallAudioMode(mode) = mode != MODE_NORMAL && mode >= 0` = E2 as FX1 applies it in `CallStateMonitor` (A7). KDoc corrected: a heads-up call does not stop the activity; ON_STOP covers screen-off / leaving the app. | `AlertPreviewTest.play_duringCall_isRefused`, `callStartsWhilePlaying_stopsAtOnce`, `modeChangeBackToNormal_keepsPlaying`, `stopAndAutoStop_removeTheModeListener`, `playAfterCallEnded_works`, `isCallAudioMode_anyRealModeOtherThanNormal`; runtime row (real call) |
| A10 minor (slider read as a percent) | `IntSliderRow`: `valueText(snapped)` computed once outside semantics; Slider `Modifier.semantics { contentDescription = label; stateDescription = shownValue }`; the value `Text` reuses it. | Compose semantics — runtime-only (no Compose UI test infra; TalkBack row) |
| B1 major, overlay part (L-B1) | StepsUnavailableHint body by cause: `OverlayPresenter.hasStepDetector()` (`SensorManager.getDefaultSensor(TYPE_STEP_DETECTOR) != null`) → pure `stepsHintBody(hasStepDetector)` = `overlay_steps_no_sensor_body` when missing, else the existing permission text. New key in all 5 locales. No contract change. | `stepsHint_withoutStepDetector_saysThePhoneCannotCountSteps`, `stepsHint_withStepDetector_asksForThePermission`; runtime row (emulator without the sensor) |
| Lead note (lint) | The guard's 2× ApplySharedPref + 2× UseKtx warnings are gone: writes use core-ktx `prefs.edit(commit = true) { … }` (synchronous on purpose, documented on `PrefsStore`). | lint 7 warnings = baseline (2 AndroidGradlePluginVersion + 5 GradleDependency) |

## Files changed
Paths under `app/src/main/java/com/shortshunter/app/` unless absolute; `res/` = `app/src/main/res/`.
- `effects/AlarmVolumeGuard.kt` — Android adapter over pure `AlarmBaseline` + `BaselineStore` / `AlarmStream`; core-ktx synchronous prefs writes.
- `effects/SirenPlayer.kt` — guard integration (`holdBaseline` / `releaseBaseline`), pure `sirenAlarmVolume`, KDoc.
- `effects/AlertPreview.kt` — `AudioModePort` + `AudioModeWatcher`, `isCallAudioMode`, refuse/stop during calls, KDoc fixed.
- `effects/OverlayPresenter.kt` — kept flash on Siren → Siren (`shown`, `keepsSirenFlash`), hint body by cause (`hasStepDetector`, `stepsHintBody`), KDoc.
- `ui/components/SettingsRows.kt` — Slider label + state description.
- `res/values{,-ko,-ja,-b+zh+Hans,-b+zh+Hant}/strings_overlay.xml` — `overlay_steps_no_sensor_body`.
- Tests: `app/src/test/java/com/shortshunter/app/effects/AlarmVolumeGuardTest.kt` (new, 11), `AlertPreviewTest.kt` (+6, fake `AudioModePort`), `OverlayPresenterTest.kt` (+4) = 21 new.
- `CLAUDE_CODE_TODO.md` — 5 FX2 rows appended (Runtime checks).
- Not touched: `ui/components/WeeklyBarChart.kt` (FX3), contracts.

## Verify
- `bash tools/verify/local_verify.sh` (after `git merge --no-edit main`):
  - `== unit tests: 307/307 passed, 0 failures, 0 errors, 0 skipped`
  - `== lint: 0 errors, 7 warnings` (2 AndroidGradlePluginVersion + 5 GradleDependency, the baseline)
  - `== kotlin warnings: 0`
  - `BUILD SUCCESSFUL`
- `python tools/verify/l10n_check.py --strict-identical` → `154 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings`
- `bash tools/verify/design_audit.sh` → `== design audit: clean`

## Design system checklist (04 §8)
- No color literals added; overlay still uses `BrandPalette` only. Siren flash `alertSiren`/`alertSirenFlash` every 500 ms now also holds while walking (04 §6).
- Overlay guarantees kept: in-place update, idempotent `hide`, callbacks cleared on show/hide (except the running flash on Siren → Siren), window flags unchanged, emergency tap wired only for Siren with emergencyLeft > 0.
- Design = function: the preview button now does nothing during a ringing/active call (P4). The Settings caption is FX3's file; see open questions.

## Localization checklist (05)
| Locale | `overlay_steps_no_sensor_body` | Length (limit) |
|---|---|---|
| en | This phone can't count steps. Warnings only. | 44 (≤ 45) |
| ko | 이 휴대폰은 걸음을 못 세서 경고만 해요 | 22 (≤ 24) |
| ja | この端末は歩数を数えられません。警告のみです | 22 (≤ 24) |
| zh-Hans | 这部手机无法计步，只会显示警告 | 15 (≤ 24) |
| zh-Hant | 這支手機無法計步，只會顯示警告 | 15 (≤ 24) |
- Glossary: warning = warning / 경고 / 警告; steps = 걸음 / 歩(数) / 步. Phone wording follows existing copy (휴대폰, 端末, 手机 / 手機). ko 해요체, ja です/ます, zh concise. No placeholders.
- M18 should re-review the ja/zh wording after the merge (FIX1 rule).

## Unverified / runtime-only (also in CLAUDE_CODE_TODO.md)
- Force stop during a siren → alarm volume back to the original after relaunch / service reconnect (needs FX1 + FX3 call sites merged).
- Preview + service siren overlapping in split screen → original alarm volume after both stop.
- Preview stops at once on an incoming heads-up call (API 31+); refused during a call on all APIs.
- Card keeps flashing while walking during a siren.
- TalkBack reads sliders as label + value text.
- No-step-detector hint body (emulator) vs. permission hint body (permission denied).

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1 — FX5 owns the file)
- FX2-1 | Alarm volume 2/7, trigger a siren, `adb shell am force-stop com.shortshunter.app`, relaunch the app / re-enable the service | Alarm volume back to 2/7 |
- FX2-2 | Split screen Settings + Shorts: start the preview, let the service siren start, walk it off | Alarm volume equals the value before the preview |
- FX2-3 | Unlocked phone: start the preview, receive a call (heads-up); tap the preview during a ringing / active call | Preview stops at once (API 31+); nothing plays during a call |
- FX2-4 | Walk at normal cadence during a siren | Card keeps alternating red / dark red every 500 ms while steps and progress update |
- FX2-5 | TalkBack on Settings sliders | "Steps to unlock, 100 steps", "Free time, Off" — never a percent |
- E6b (update expected copy) | Device without step detector | Same as E6a, but the hint body reads "This phone can't count steps. Warnings only." (localized) |

## Open questions / assumptions
- Assumed the preview should refuse silently during a call (no new caption): `SettingsScreen.kt` is FX3's, and a user in a call is not expected to be previewing. The `PreviewButton` KDoc in `ui/settings/SettingsScreen.kt` still says ON_STOP covers "call" — FX3/Lead may want to adjust that wording.
- Below API 31 a call that starts during the 3 s preview is not detected until the preview ends (spec: poll on play only).
- If the preview is playing when the service siren starts, the preview's `stop()` (SettingsScreen stops it on Warning/Siren) leaves the alarm volume at the siren's level because the siren still holds the guard — intended.

## blocked_by
- none (the `restorePending` call sites belong to FX1 / FX3).

## contract_change_request
- none
