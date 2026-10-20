# M06 Agent Report — attempt 1

## Files changed
- app/src/main/java/com/shortshunter/app/env/SleepWindow.kt — pure `contains` (half-open, midnight wrap, start==end empty) + `minuteOfDay(nowMs, zone)`
- app/src/main/java/com/shortshunter/app/env/ScreenStateMonitor.kt — SCREEN_OFF/ON receiver; `RECEIVER_NOT_EXPORTED` on API 33+; idempotent start/stop
- app/src/main/java/com/shortshunter/app/env/CallStateMonitor.kt — `isInCall()` from `AudioManager.mode` (+ API-guarded 30/33 modes); API 31+ `OnModeChangedListener` on `mainExecutor`, else 1000 ms main-`Handler` poll; edge-only `onChange`
- app/src/main/java/com/shortshunter/app/env/StepSensor.kt — `StepPort` over `TYPE_STEP_DETECTOR`, `SENSOR_DELAY_NORMAL`, main `Handler`; API 29+ `ACTIVITY_RECOGNITION` check; replace-callback on re-start
- app/src/test/java/com/shortshunter/app/env/SleepWindowTest.kt — 6 tests

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 | `SleepWindowTest.sameDayWindowIsHalfOpen`, `midnightWrap` (23:00 T, 06:59 T, 07:00 F, 12:00 F), `startEqualsEndIsEmpty`, `dayBoundaries` | PASS |
| AC2 | `SleepWindowTest.minuteOfDaySeoulVsUtc` (15:30Z → 00:30 KST), `minuteOfDayEpochAndSecondsTruncated` | PASS |
| AC3 | verify.sh android tier: ANDROID COMPILE OK vs android-35. Guards: `RECEIVER_NOT_EXPORTED` ≥33, `OnModeChangedListener`/`mainExecutor` ≥31 (listener stored as `Any?` so class loads <31), `MODE_CALL_SCREENING` ≥30, `MODE_CALL_REDIRECT`/`MODE_COMMUNICATION_REDIRECT` ≥33, `ACTIVITY_RECOGNITION` check ≥29 | PASS (compile); lint NewApi run is local-Gradle |
| AC4 | `stop()` in each class: `unregisterReceiver`, `removeCallbacks(poll)` + `removeOnModeChangedListener`, `unregisterListener`; all guarded by started flags (idempotent). No new permissions (audio mode needs none; ACTIVITY_RECOGNITION declared by Lead/M09) | PASS (code review); runtime-only leak check logged |
| AC5 | Logged in CLAUDE_CODE_TODO.md "Runtime checks" | logged |

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M06 tools/verify/verify.sh all`
- pure: 24/24 tests (6 from SleepWindowTest) · android compile: ok
- unverified (androidx/kotlinx): none owned by M06 (MainActivity.kt, settings/SettingsRepository.kt belong to other modules)

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Real incoming/outgoing call (incl. VoIP) toggles `CallStateMonitor` on API 31+ and <31 poll path
- Screen off/on broadcasts delivered to `ScreenStateMonitor` while service running
- Step detector counts on a Samsung device; `start()` returns false when ACTIVITY_RECOGNITION denied

## Open questions / assumptions
- `StepSensor.start()` also returns false if `registerListener` fails (spec silent; treated same as "no sensor").
- `ScreenStateMonitor.stop()` swallows `IllegalArgumentException` from a double unregister (defensive; no state leaks).
- `CallStateMonitor.start()` seeds the baseline from the current mode without firing `onChange`; caller should read `isInCall()` at start if needed.
- Manifest must declare `android.permission.ACTIVITY_RECOGNITION` (Lead-owned manifest; not checked by M06).

## blocked_by
- none

## contract_change_request
- none

## Attempt 2 — StepPort.isAvailable() (contract change 2026-10-21)
- Changed: `env/StepSensor.kt` — `override fun isAvailable()` = permission (API 29+ `ACTIVITY_RECOGNITION`) + `TYPE_STEP_DETECTOR` lookup, no registration. Check lives in private `availableSensor(): Sensor?`, shared by `isAvailable()` and `start()` (start behaviour unchanged).
- Evidence: android-tier compile vs android-35 OK. `isAvailable()` result on a device is a runtime-only check (no sensor/permission in the sandbox); covered by the existing StepSensor runtime item in CLAUDE_CODE_TODO.md.
- Verify: `VERIFY_OUT=/tmp/sh-verify-M06b tools/verify/verify.sh all` and the background retry with `VERIFY_OUT=/tmp/sh-verify-M06` both — pure OK (100/100 tests) · android compile OK. First run showed 1 failure in M07-owned `AlertControllerTest` (not M06); retry after ~1 min green. blocked_by: none.
