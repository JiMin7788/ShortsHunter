# FIX1 — fixes from FINAL_V1 attempt 1 (A: Android code, B: design/function + parity, C: goals/docs/release)

Source verdicts: `docs/reports/FINAL_V1_{A,B,C}_verdict.json` (issue numbers below = position in each `issues[]`,
1-based). Every agent reads the verdict entries assigned to it — they contain repro + suggested fix. Lead decisions
below override a suggested fix where they differ. Ownership re-assignments are for FIX1 only.

## Lead decisions
- L-A1 ScreenOff clears `rearmRequired` (strict window kept). Resuming Shorts after screen-on inside the strict window
  therefore starts the siren at once (strict), outside it the normal flow. Restores the invariant
  `rearmRequired ⇒ shortsVisible`. Update `AlertStateMachineTest` ac5-style expectations accordingly.
- L-A2 One process-wide `effects/AlarmVolumeGuard` (Lead created the API; M12-owned) owns the STREAM_ALARM baseline:
  persisted synchronously, first holder saves, last restores, `restorePending()` on service connect and app launch.
- L-A4 `Allowed + AllowanceElapsed`: if `env.allowanceLeftMs >= 1_000` (a new day began) re-enter Allowed (new
  AllowanceInfo + ScheduleAllowanceEnd), else detect with free time 0 (absorbs timer jitter).
- L-A15 E6 edge (start() fails after isAvailable() = true → ≤ 1 effect pass of siren, counted) — accepted, documented
  as runtime-only (registerListener failing on a present, permitted sensor).
- L-B1 Devices without a step detector are told so: Home problem card + onboarding step 3 line + cause-specific hint
  body. No contract change (presenter/UI query the sensor themselves).
- L-B3 Android discloses strict mode (Settings emergency caption; overlay copy unchanged).
- L-B7 Chart shows per-day values above bars (Android, like iOS).
- L-C1 App Store free-time copy = the in-app rule (R3); 00 D11 wording tightened by the Lead.
- New/changed user strings are written in **all 5 locales** by the fixing agent (glossary 05 §5); M18 re-reviews
  the ja/zh wording after the merge.

## FX1 — core (alert / detect / env / stats glue)
Owns for FIX1: `alert/AlertStateMachine.kt`+test, `alert/AlertController.kt`+test, `detect/ShortsHunterService.kt`,
`detect/GoneFilter.kt`+test, new pure `detect/VisibilityTracker.kt`(name free)+test, `env/CallStateMonitor.kt`,
`stats/StatsRepository.kt` (extract the merge step into a pure function + test only).
Issues: A1 (L-A1), A3 (screen-off guard), A4 (L-A4), A6 (settingsLoaded), A7 (mode != NORMAL && mode >= 0),
A11 (seed strictUntilMs from the emergency log once loaded — controller method, tested), A13 (extract service
visibility bookkeeping + StatsRepository merge into pure, tested code), A16 (controller `refreshOverlay()` when the
emergency log finishes loading during a Siren), A2 part (service `onServiceConnected` calls
`AlarmVolumeGuard.restorePending(this)` first), A15 (document only).

## FX2 — effects + components
Owns for FIX1: `effects/**` (incl. `SirenPlayer.kt`, `AlarmVolumeGuard.kt`, `AlertPreview.kt`, `OverlayPresenter.kt`),
`ui/components/**` except `WeeklyBarChart.kt`, `ui/theme/**`, `res/values*/strings_overlay.xml`,
`res/values*/strings_components.xml` (5 locales).
Issues: A2 + A8 (SirenPlayer uses the guard; preview and service share it; test the holder logic with a pure
extraction or fakes), A5 (no flash reset on Siren → Siren), A9 (preview refuses/stops while
`AudioManager.mode != MODE_NORMAL`, listener on API 31+ while playing; KDoc fixed), A10 (slider semantics),
B1 overlay part (hint body by cause; new `overlay_steps_no_sensor_body`, CJK ≤ 24).

## FX3 — app UI
Owns for FIX1: M17 files (`MainActivity.kt`, `ui/home/**`, `ui/stats/**`, `ui/settings/**`, `ui/onboarding/**`,
`ui/Permissions.kt`), `ui/components/WeeklyBarChart.kt`, `res/values*/strings_{onboarding,home,settings,stats}.xml`
(5 locales).
Issues: B1 UI part (`Permissions.hasStepDetector`, Home card, onboarding step 3), B3 (strict caption, plurals),
B7 (valueLabels on WeeklyBarChart + StatsScreen), B10 (sleep caption), C8 (debug-dump disclosure mentions on-screen
text + debug log, all locales; keep the Play disclosure otherwise verbatim), A2 part (`MainActivity.onCreate` →
`AlarmVolumeGuard.restorePending(applicationContext)`).

## FX4 — iOS
Owns for FIX1: `ios/**` (all 5 locales of new/changed keys).
Issues: B2 (notifications-off Home card + shield subtitle; persist notificationsAllowed to the App Group),
B4 (Run setup again → Settings About), B5 (align shared-concept keys/English with Android), B6 (Stats empty state;
optional limits tile), B8 (resisted caption), B9 (granted wording; walk total from shield start), B11 (Skip label,
notification consequence caption, progress bar), B12 (background token inside each screen). Re-run core tests
(WSL Swift) and catalog checks.

## FX5 — release docs (M18)
Owns: `docs/release/**`. Issues: C1 (App Store free-time + motion copy, 5 locales), C10 (Data-safety note on the
androidx signature permission), C11 (runtime plan: English strings / keys), new runtime-plan rows for FIX1
(screen lock None, force-stop during siren → alarm volume restored, no-step-detector card, strict caption,
chart values, iOS notifications-off card). After FX1-FX4 merge: re-review the ja/zh wording of every new key.

## Lead
C2 (release section in CLAUDE_CODE_TODO), C3-C7 (00 E5/Core Flow/D11, 01 §1/§3/§5/§6, CLAUDE.md, 02, M13/M15 specs),
C9 (versionName 1.0.0), C12 (history correction), C13 (TODO hygiene), A12 (remove EmojiCompatInitializer),
A14 (signing steps in TODO).
