# M14 Agent Report — attempt 1

Branch: `wave5/M14` · Goals served: G1 (F3 TikTok, F4 free time, F6 vibration off, F1 emergency fail-closed), G5, G6

## Files changed
- `app/src/main/java/com/shortshunter/app/detect/ShortFormRules.kt` — `ShortFormRule.wholeApp` (D9); `YOUTUBE`/`INSTAGRAM` alias `TargetApps`; `DEFAULT` = YouTube + Instagram rules + one shared whole-app rule for every `TargetApps.TIKTOK` package.
- `app/src/main/java/com/shortshunter/app/detect/ShortFormClassifier.kt` — `isShortForm` returns `true` for a `wholeApp` rule right after the rule lookup (no node visited, no `child()` call); KDoc updated. Marker path unchanged.
- `app/src/main/java/com/shortshunter/app/alert/AlertStateMachine.kt` — Lead seam replaced with D8: free-time branch in `detect()` (order re-arm → sleep → strict → free time → zero delay → warning); `Allowed` rows (ShortsGone → Idle + teardown, AllowanceElapsed → `detect()` from Idle with `allowanceLeftMs = 0`, rest no-op); `stop(Allowed)` = `[CancelAllowanceEnd, HideOverlay]`; `minutesLeft()` = saturating `ceil(left / 60 000.0)`.
- `app/src/main/java/com/shortshunter/app/settings/AppSettings.kt` — appended `tiktokEnabled = true`, `dailyAllowanceMin = 0`; `VIBRATION_RANGE = 0..10`, `ALLOWANCE_RANGE = 0..120`; `normalized()` coerces the allowance; `toAlertConfig()` maps `dailyAllowanceMs`; `enabledPackages()` adds `TargetApps.TIKTOK` when on; `PKG_*` alias `TargetApps`.
- `app/src/main/java/com/shortshunter/app/settings/SettingsRepository.kt` — persists `tiktok_enabled`, `daily_allowance_min`. The key mapping moved out of the class into `internal` top-level `Preferences.toAppSettings()` / `MutablePreferences.putAppSettings()` / `SettingsKeys` so it can be unit-tested; behavior and existing key names unchanged.
- `app/src/main/java/com/shortshunter/app/settings/EmergencyLog.kt` — pure `usedTodayOrLocked(entries, loaded, nowMs, zone)`.
- `app/src/main/java/com/shortshunter/app/settings/EmergencyLogRepository.kt` — `loaded: StateFlow<Boolean>` (set after the initial read + merge, also when the read throws `IOException`); `usedToday` is fail-closed via `usedTodayOrLocked`; KDoc says so and says UI must count from `entries`.
- Tests: `alert/AlertStateMachineTest.kt` (+15), `detect/ShortFormClassifierTest.kt` (+4), `settings/AppSettingsTest.kt` (+5, 2 changed — see AC12), `settings/EmergencyLogTest.kt` (+3), new `settings/SettingsRepositoryTest.kt` (5).
- `CLAUDE_CODE_TODO.md` — 3 device-only rows appended (Runtime checks).

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 TikTok whole app, zero `child()` | `ShortFormClassifierTest.m14ac1_everyTikTokPackage_trueForAnyTree_zeroChildCalls` (5 packages × 5 trees incl. empty, invisible, 5 000-wide, deeper than MAX_DEPTH; sums `childCalls` over every fake node = 0), `m14ac1_defaultRules_tikTokWholeApp_youTubeInstagramByMarker`, `m14_wholeAppHonoredForCustomRules` | PASS |
| AC2 YouTube/Instagram unchanged | All 20 MVP classifier tests unchanged and passing; `m14ac2_youTubeInstagramAliasTargetApps` | PASS |
| AC3 Free time → Allowed | `AlertStateMachineTest.m14ac3_freeTimeEntersAllowedWithInfoCardAndTimerOnly` (exact `[ShowOverlay(AllowanceInfo(2)), ScheduleAllowanceEnd(90_000)]`), `m14ac3_minutesLeftRoundsUpAndSaturates` (1 ms → 1, 60 000 → 1, 60 001 → 2, huge → Int.MAX_VALUE), `m14ac3_noFreeTimeLeftGivesNormalWarning` | PASS |
| AC4 Allowed + ShortsGone | `m14ac4_shortsGoneFromAllowedTearsDown` | PASS |
| AC5 Allowed + AllowanceElapsed | `m14ac5_allowanceElapsedStartsNormalWarning` (also with a residual env allowance → forced 0), `m14ac5_allowanceElapsedInSleepWindowGoesToSleepAlert`, `m14ac5_allowanceElapsedWithZeroDelayGoesToSirenOrHint` (siren, and E6 hint when steps unavailable), `m14ac5_fullFlowFreeTimeThenWarningThenSiren` | PASS |
| AC6 Priority strict / sleep / re-arm | `m14ac6_strictIgnoresFreeTimeUntilItExpires`, `m14ac6_sleepWindowBeatsFreeTime`, `m14ac6_rearmBeatsEverything` | PASS |
| AC7 ScreenOff / CallStarted / in-call from Allowed | `m14ac7_screenOffCallStartedAndInCallFromAllowedTearDown` (in-call × every event incl. AllowanceElapsed and ShortsGone) | PASS |
| AC8 Stale AllowanceElapsed | `m14ac8_staleAllowanceElapsedIsNoOp` (Idle, Idle+visible, Warning, Siren, SleepAlert × 3 envs) | PASS |
| AC9 D3 with free time left | `m14ac9_d3AfterStepUnlockHonorsFreeTimeLeft` (→ Allowed with siren teardown first; with 0 → Warning) | PASS |
| (§2 rest) Allowed other events no-op | `m14_allowedIgnoresOtherEvents` | PASS |
| AC10 AppSettings v2 | `AppSettingsTest.defaultsMatchSpec`, `m14ac10_rangesV2`, `normalizedClampsBelowRange`/`AboveRange` (allowance −5 → 0, 121 → 120), `m14ac10_vibrationZeroAllowedAndMapped`, `m14ac10_allowanceInRangeKeptAndMappedToMs`, `toAlertConfigMapsFields`, `toAlertConfigUsesNormalizedValues`, `m14ac10_enabledPackagesTikTokOnOff`, `m14ac10_packageConstantsAliasTargetApps` | PASS |
| (§3) Repository keys / old installs | `SettingsRepositoryTest.oldInstallWithoutV2KeysReadsV2Defaults`, `v2KeysPersistedUnderSpecNames`, `roundTripKeepsEveryField`, `freshInstallReadsDefaults`, `storedOutOfRangeValuesAreNormalizedOnRead` (pure `Preferences` objects). Real DataStore file upgrade: runtime-only (TODO row) | PASS (+ runtime row) |
| AC11 Emergency log fail-closed | `EmergencyLogTest.m14ac11_usedTodayOrLockedIsMaxWhileNotLoaded`, `m14ac11_usedTodayOrLockedCountsWhenLoaded`, `m14ac11_notLoadedRejectsEmergencyUnlockInStateMachine` (MAX → `EmergencyRejected`, loaded → unlock). `loaded` flip timing in the repository: runtime-only (DataStore + Main dispatcher) | PASS (+ runtime row) |
| AC12 Existing tests + verify green | 132/132. Changed expectations (intentional): `AppSettingsTest.normalizedClampsBelowRange` — vibration probe moved 0 → −1 and expects 0 (F6: 0 is valid now); `AppSettingsTest.enabledPackagesAllCombinations` — pins `tiktokEnabled = false` (D9: TikTok defaults on). Other edits to existing tests only add assertions for the new fields. No state-machine or classifier MVP test changed. | PASS |

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines:
  - `== unit tests: 132/132 passed, 0 failures, 0 errors, 0 skipped` (AlertStateMachineTest 48, AlertControllerTest 24, ShortFormClassifierTest 24, AppSettingsTest 15, EmergencyLogTest 10, SleepWindowTest 6, SettingsRepositoryTest 5)
  - `== lint: 0 errors, 6 warnings` (all dependency/AGP version notices in Lead-owned `gradle/**`)
  - `== kotlin warnings: 0`
  - `BUILD SUCCESSFUL in 16s`

## Design system checklist (04 §8, items that apply)
- N/A — no UI, overlay or resource changes in M14.

## Localization checklist (05 §2-§3, if strings changed)
- N/A — no strings added or changed.

## Hard rules
- P1: no network/analytics code. P2: the whole-app rule reads no node at all; no screen text stored. P3: no actions on other apps. P4: `stop(Allowed)` is part of every ScreenOff / CallStarted / in-call transition (AC7).

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- SettingsRepository upgrade over a real MVP DataStore file (new keys read defaults, both persist).
- EmergencyLogRepository: `loaded` flips after the cold-start read; emergency rejected only until then.
- TikTok whole-app detection on a device. It goes live (on by default) as soon as M14 merges, because the current `ShortsHunterService` already uses `enabledPackages()` and `ShortFormRules.DEFAULT`. The settings toggle only arrives with M17.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- M14-1 Free time (needs M13 + M16): daily free time 5 min → open Shorts → info card "5 min" ~3 s, no vibration; keep watching 5 min → vibration + warning → siren after the delay.
- M14-2 Free time leave/return: leave Shorts while in free time → card gone, no alert later; come back → card with the remaining minutes.
- M14-3 Free time vs sleep / strict: inside the sleep window with free time left → sleep alert (vibration + sleep card), not the free-time card; within 30 min after an emergency unlock → siren immediately despite free time left.
- M14-4 Vibration 0: set vibration count 0 → warning card and siren with no vibration.
- M14-5 TikTok (live from the M14 merge; toggle part needs M17): with the default on, any TikTok-family screen starts the flow. With the toggle off, nothing happens.
- M14-6 Emergency fail-closed: cold start into a siren → emergency button works once the log has loaded (normally < 1 s) and the 3/day count is correct after a restart.
- M14-7 Settings upgrade: MVP build → v1 build over it → previous values kept, TikTok on, free time off.

## Open questions / assumptions
- **M17 integration risk (Lead, please route):** `ui/home/HomeScreen.kt` (M17) still shows `emergencyRepo.usedToday(...)`. With fail-closed it can show `2147483647/3` until load, and when the stored log is empty `entries` does not re-emit (same `emptyList()`), so the wrong value can stay until the next resume. M17 must count from `entries` (e.g. `EmergencyLog.countOnDay`) as the spec says; `SettingsScreen.kt` already does. If M14 merges before M17, the Home card shows this value in the meantime.
- The free-time branch depends only on `env.allowanceLeftMs > 0` (as written in the spec), not on `cfg.dailyAllowanceMs`. M16's `EnvPort.allowanceLeftMs()` must return 0 when the allowance is off.
- With vibration 0 the reducer still emits `Vibrate(0)`. `VibrationController.pulse` already returns early for `count <= 0` (frozen M05 file, read only), so no change was needed (F6 is a range change only).
- No `ALLOWANCE_STEP` constant added; the spec gives "UI step 5" only as a UI note. `normalized()` does not round to 5.
- `Allowed.untilMs = now + left` is plain addition (spec formula). It is for information only; the reducer never reads it, and `left` is at most 120 min in practice.
- AllowanceElapsed → `detect()` returns detect's effects unchanged (no extra `HideOverlay`). Each outcome reachable from Allowed shows a new overlay (warning / sleep / siren / hint) that replaces the free-time card in place.

## blocked_by
- none

## contract_change_request
- none

## Follow-up (M13 review)
- `SettingsRepository` and `EmergencyLogRepository`: their `preferencesDataStore` delegates now set `corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }`. A corrupt file is reset (settings go back to defaults, the emergency log becomes empty) instead of every read and write failing for the rest of the install. The trade-off is that a corrupt emergency log loses its history, so today's 3/day count restarts. This is accepted because the alternative was a log that could never be written again.
- `EmergencyLogRepository.record()`: after a successful `edit`, memory is re-synced as `EmergencyLog.merge(onDisk, memory, atMs)`. A failed initial read therefore no longer leaves memory without the stored history for the whole process, which matters for the fail-closed limit. If the write fails, memory keeps the new entry as before.
- New pure helper `EmergencyLog.merge(stored, memory, nowMs)` (union, dedupe, prune, sort). The initial load uses it too.
- Tests: `EmergencyLogTest.mergeUnionsDedupesSortsAndPrunes` and `resyncAfterFailedInitialReadRestoresStoredHistory` (memory 1 → re-synced 3 → count 3).
- Runtime-only: replacing a corrupt file and the re-sync timing need a real DataStore file on a device. Both are covered by the existing TODO rows for M14 `SettingsRepository` and `EmergencyLogRepository`.
- Verify after `git merge main`: `== unit tests: 135/135 passed, 0 failures, 0 errors, 0 skipped`, `== lint: 0 errors, 6 warnings`, `== kotlin warnings: 0`, `BUILD SUCCESSFUL`.
