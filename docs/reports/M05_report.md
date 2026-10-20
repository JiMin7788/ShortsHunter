# M05 Agent Report — attempt 1

## Files changed
- `app/src/main/java/com/shortshunter/app/effects/VibrationController.kt` — new; `VibrationPort` (waveform 250 on / 150 off × count, API-guarded vibrator lookup + alarm attributes)
- `app/src/main/java/com/shortshunter/app/effects/SirenPlayer.kt` — new; `SirenPort` (looping `R.raw.siren` on USAGE_ALARM, D6 alarm-volume set/restore)
- `app/src/main/java/com/shortshunter/app/effects/OverlayPresenter.kt` — new; `OverlayPort` (programmatic card in TYPE_ACCESSIBILITY_OVERLAY window, update-in-place, countdown + flash via main Handler)
- `app/src/main/res/values/strings_overlay.xml` — new; 8 Korean overlay strings

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 | Each class `: VibrationPort` / `: SirenPort` / `: OverlayPort`, overriding exactly the contract methods; `verify.sh all` → ANDROID COMPILE OK | done |
| AC2 | `VibrationController.resolveVibrator()` uses `VibratorManager` only under `SDK_INT >= S` (31), else deprecated `VIBRATOR_SERVICE`; `pulse()` uses `VibrationAttributes` only under `SDK_INT >= TIRAMISU` (33). `createWaveform(LongArray,Int)` is API 26 | done (compile) |
| AC3 | `SirenPlayer`: `savedAlarmVolume` captured once, `restoreVolume()` nulls it before restoring (restore-once); called from `stop()` and the start `catch`. `start()` while playing only re-applies volume; `stop()` when idle = no player, nothing saved → no-op | done (code review; runtime-only check logged) |
| AC4 | `OverlayPresenter.show()` reuses the single `root` and only `addView`s when `!attached`; `handler.removeCallbacksAndMessages(null)` on every `show()` (model change) and in `hide()`; `hide()` uses `removeViewImmediate` and clears `attached`; emergency lambda reset on hide/model change | done (code review; runtime-only check logged) |
| AC5 | `layoutParams()`: MATCH_PARENT × WRAP_CONTENT, `FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL or FLAG_LAYOUT_IN_SCREEN`, `TYPE_ACCESSIBILITY_OVERLAY`, `PixelFormat.TRANSLUCENT`, gravity TOP | done (runtime pass-through check logged) |
| AC6 | All visible text via `R.string.overlay_*` in `strings_overlay.xml`; no hard-coded strings in Kotlin | done |
| AC7 | Runtime items appended to `CLAUDE_CODE_TODO.md` → "Runtime checks" | done |

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M05 tools/verify/verify.sh all`
- pure: 24/24 tests · android compile: ok
- unverified (androidx/kotlinx): none of M05's files (others: `MainActivity.kt`, `settings/SettingsRepository.kt`)

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Siren audible in silent/vibrate mode and volume restored after stop
- Overlay drawn over YouTube/Instagram; touches below the card reach the app; countdown/flash visuals
- Vibration pattern felt on device (API 26-30 and 31+ paths)

## Open questions / assumptions
- Waveform starts with a 0 ms delay, then alternates 250 on / 150 off (no trailing off segment).
- `volume` is clamped to 0..1 before computing the D6 target.
- `count <= 0` → `pulse` is a no-op.
- Emergency button is hidden (GONE) for Warning/Sleep models; spec only defines it for Siren.
- Card has extra 16 dp top padding so text is not under the status bar (FLAG_LAYOUT_IN_SCREEN); colors chosen: amber #E68A00, red #D32F2F / dark red #6A0F0F, dark blue #1A237E.
- If `addView` throws (e.g. service not connected), `show()` logs and returns without rendering.

## Attempt 1 follow-up
- Following Lead's request, VibrationController now passes `AudioAttributes(USAGE_ALARM)` to `vibrate()` on API 26-32 so DND does not suppress the pulses; the 33+ `VibrationAttributes` path is unchanged. `verify.sh android` was re-run after this change.

## Attempt 2 (contract change: `OverlayModel.StepsUnavailableHint`)
- `OverlayPresenter.show()` now handles `StepsUnavailableHint` with a gray card (#424242), using title and body from `overlay_steps_unavailable_title` / `overlay_steps_unavailable_body`. The button is hidden and the card does not flash.
- After 3 s the card hides itself: the `autoHide` Runnable calls `hide()` via `handler.postDelayed(autoHide, 3_000)`. Every later `show()` or `hide()` cancels that timer through `removeCallbacksAndMessages(null)`.
- `strings_overlay.xml` has 2 new Korean strings.
- Verify: `VERIFY_OUT=/tmp/sh-verify-M05 tools/verify/verify.sh all` gives ANDROID COMPILE OK.
  - The first `all` run had 2 failing pure tests from other modules: `AlertStateMachineTest.ac10_*` and `AlertControllerTest.stepsUnavailable_*`. Their owners were editing those files in parallel.
  - On the re-run, `verify.sh pure` passed 100/100 tests.
- Runtime-only: hint card visible for 3 s and auto-hides. This is logged in CLAUDE_CODE_TODO.md.

## blocked_by
- none

## contract_change_request
- none
