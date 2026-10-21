# FZ1 Agent Report — attempt 1 (FIX3, app UI)

Branch: `fix3/FZ1` (main merged first) · Issue: FINAL_V1 B2 attempt 2, issue 1 (blocker, runtime-confirmed crash)

## Cause
`rememberCallAudioMode()` (`ui/settings/SettingsScreen.kt`, FX3 follow-up) registered the `AudioManager`
`OnModeChangedListener` in `LifecycleStartEffect` and removed it in `onStopOrDispose`. lifecycle-runtime-compose 2.8.3
runs that block on ON_STOP and again on dispose. The second `removeOnModeChangedListener` throws
`IllegalArgumentException` from `Activity.onDestroy` on API 31+. This happens on rotation, a dark-mode switch, an
app-language change, or when the system destroys the activity while Settings is shown.

## Fix
- `ui/settings/SettingsFormat.kt` — new pure `RunOnce(action)`: the action runs on the first `run()` only.
- `ui/settings/SettingsScreen.kt` — `listenModeChanges` returns `RunOnce { removeOnModeChangedListener(listener) }`,
  so `onStopOrDispose` can call it twice safely. A later ON_START runs the effect again and gets a new registration
  with its own guard.
- Test: `SettingsFormatTest.runOnce_runsTheActionOnlyOnce`.

## Audit of lifecycle cleanups in M17 files (MainActivity, ui/home, ui/stats, ui/settings, ui/onboarding)
| Site | Cleanup | Repeat-safe? |
|---|---|---|
| `SettingsScreen.rememberCallAudioMode` `LifecycleStartEffect(audio)` | listener removal | now yes (RunOnce) |
| `SettingsScreen.PreviewButton` `DisposableEffect(preview) { onDispose { preview.stop() } }` | `AlertPreview.stop()` | yes: `stop()` is idempotent (returns early when not playing; `timer.cancel()` and `unwatch()` are guarded) |
| `SettingsScreen.PreviewButton` `LifecycleEventEffect(ON_STOP) { preview.stop() }` | same `stop()` | yes |
| `SettingsScreen.rememberCallAudioMode` `LifecycleEventEffect(ON_RESUME)` | none (only reads the mode) | n/a |
No `LifecycleResumeEffect`, and no other `DisposableEffect` / `LifecycleStartEffect`, in M17 files (grep).

## Verify
- `bash tools/verify/local_verify.sh`: `== unit tests: 398/398 passed, 0 failures, 0 errors, 0 skipped` ·
  `== lint: 0 errors, 7 warnings` (2 AndroidGradlePluginVersion + 5 GradleDependency notices only) ·
  `== kotlin warnings: 0` · `BUILD SUCCESSFUL in 1m 51s`
- `python tools/verify/l10n_check.py --strict-identical`: 162 keys, 0 errors, 0 warnings
- `bash tools/verify/design_audit.sh`: `== design audit: clean`

## Runtime plan rows (FX5 / M18) — runtime-only (unit tests can't drive the activity lifecycle)
- API 31+, Settings open: rotate the device → no crash, Settings is still shown, and the Preview button state is right
  (enabled when idle, "Not available during a call." while a call rings).
- API 31+, Settings open: toggle dark mode from Quick Settings → no crash, Settings redraws in the new theme.
- API 33+, Settings open: Settings → Language row → pick another language → back → no crash, strings in the new
  language. FINAL_V1 A2 confirmed with javap that LifecycleStartEffectImpl does not clear the result on ON_STOP, so
  dispose runs the cleanup again.
- API 31+, Developer options "Don't keep activities" on, Settings open → Home → reopen the app → no crash.
- After each of the above, an incoming call still disables the Preview button live (the listener is registered again
  on ON_START).

## Addition — sensor card independent of the permission (FINAL_V1 A2 issue 2)
- `ui/home/HomeStatus.kt`: `stepSensorMissing` is replaced by the pure `stepProblem(activityAllowed, hasStepDetector)`,
  which returns `SENSOR` whenever there is no detector, `PERMISSION` when the detector exists but the permission is
  denied, and `NONE` otherwise.
- `ui/home/HomeScreen.kt`: shows exactly one card from it. Without a detector that is the sensor card (no tap); the
  permission card is hidden, because granting cannot help.
- `ui/onboarding/OnboardingScreen.kt` step 3: without a detector it shows the body plus the sensor line, and the
  bottom button is a plain "Next". There is no grant button, permission status, skip warning or "Skip" label.
- Tests: `HomeStatusTest.stepProblem_noDetector_isSensorCardOnly_whateverThePermission` (no detector + denied → sensor
  only) and `stepProblem_withDetector_permissionCardOnlyWhenDenied`.
- Assumption: `getDefaultSensor(TYPE_STEP_DETECTOR)` does not depend on ACTIVITY_RECOGNITION. Android 10+ lists
  permission-guarded sensors and checks the permission when a listener registers. A device with the sensor and a
  denied permission therefore still gets the permission card.
- Runtime row: on the emulator (no step detector), `adb shell pm revoke com.shortshunter.app
  android.permission.ACTIVITY_RECOGNITION` → Home shows only the "Step sensor" card; re-running setup, step 3 shows
  the sensor line and "Next". On a phone with the sensor and the permission denied → permission card + grant flow as
  before.
- Verify: `== unit tests: 400/400 passed` · `== lint: 0 errors, 7 warnings` (version notices only) ·
  `== kotlin warnings: 0` · `BUILD SUCCESSFUL`; l10n strict 0 errors; design audit clean.

## blocked_by
- none

## contract_change_request
- none
