# FS1 Agent Report — attempt 1

Branch: `sound/FS1` · Spec: `docs/modules/M19_SOUND_V1.md` §FS1 · Binding: `docs/06_SOUND.md`, D6, D15, P4

## Files changed
- `app/src/main/java/com/shortshunter/app/alert/AlertStateMachine.kt` — Siren + Step with steps left: `ShowOverlay`
  then `UpdateSiren(rem, max(cfg.unlockSteps, rem))`; last step: siren stop effects, then
  `PlayUnlockSound(cfg.sirenVolume)`, then the D3 re-detect effects (unchanged).
- `app/src/main/java/com/shortshunter/app/effects/SirenPlayer.kt` — intro → loop (gapless `setNextMediaPlayer`, plus
  a completion-listener fallback), `progress()` speed/pitch via `PlaybackParams` (kept for later while the intro
  plays), `playUnlock()` under `AlarmVolumeGuard`, constructor flag `withIntro` (default true), pure helper
  `sirenPlaybackSpeed` + `SIREN_MIN_SPEED`.
- `app/src/main/java/com/shortshunter/app/effects/AlertPreview.kt` — uses `SirenPlayer(..., withIntro = false)`
  (loop only, speed 1.0); KDoc.
- `app/src/test/java/com/shortshunter/app/alert/AlertStateMachineTest.kt` — 7 existing expectations updated
  (`unlockStop`, `UpdateSiren`), 7 new `fs1_*` tests.
- `app/src/test/java/com/shortshunter/app/alert/AlertControllerTest.kt` — the fake siren logs progress/unlock; 1
  expectation updated, 4 new `fs1_*` tests.
- `app/src/test/java/com/shortshunter/app/effects/AlertPreviewTest.kt` — the fake records progress/unlock; 1 new test.
- `app/src/test/java/com/shortshunter/app/effects/SirenPlayerTest.kt` — new, the speed curve (4 tests).
- `app/src/main/java/com/shortshunter/app/detect/ShortsHunterService.kt` — (Lead re-assignment, P4) screen off and
  call start also call `siren.stop()` so the unlock fanfare is cut.
- `CLAUDE_CODE_TODO.md` — 6 device rows (Runtime checks).

`AlarmVolumeGuard.kt` did not need to change: the unlock sound uses the same acquire/release pair as the siren.

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| Siren + Step with steps left → also `UpdateSiren(rem, max(unlockSteps, rem))` | `fs1_stepWithStepsLeftEmitsUpdateSirenAfterTheCard`, `fs1_updateSirenTotalIsNeverBelowStepsRemaining`, `ac1_happyPath…`, `ac12_…`; controller `fs1_eachStepReportsProgressAfterTheCard_…` | PASS |
| Last step → siren stop effects, then `PlayUnlockSound(cfg.sirenVolume)`, then the D3 re-detect | `fs1_lastStepPlaysUnlockWithConfiguredVolumeAfterStopEffects`, `fs1_d3RedetectIntoSirenComesAfterTheUnlockSound`, `fs1_d3RedetectIntoSleepAlertKeepsTheUnlockSound`, `ac4_*`, `ac10b_d3RedetectWithoutSteps`, `m14ac9_*`; controller `fs1_d3RedetectRunsAfterTheUnlockSound`, `fs1_strictRedetectStartsTheNewSirenAfterTheUnlockSound` | PASS |
| Never on emergency, ScreenOff, CallStarted, in-call, StepsUnavailable, D1 exit | `fs1_neverOnEmergencyScreenOffCallStepsUnavailableOrD1Exit`; exhaustive `fs1_soundEffectsOnlyFromStepsWalkedInSiren` (6 states × visible × 9 events × 5 envs × stopSirenOnExit: sound effects only for a Step in Siren outside a call); controller `fs1_emergencyScreenOffCallAndStepsUnavailableNeverPlayTheUnlockSound` | PASS |
| SirenPlayer: `siren_intro` once, then `siren` looped gaplessly | `SirenPlayer.start` / `prepareIntro` / `onIntroDone` (by review); intro that cannot be prepared → loop alone; intro error → completion → loop started; device row | review + runtime |
| `progress()` speed = pitch = 1.0 − 0.38 × walked/total on the loop, remembered during the intro | `SirenPlayerTest` (endpoints, linearity, monotonic + bounds over 1000 steps, clamping/overflow); wiring by review: during the intro only `speed` is stored (setting `PlaybackParams` on the prepared loop would start it), `onIntroDone` applies it; device row | PASS (pure) + review + runtime |
| `playUnlock()` once on USAGE_ALARM under `AlarmVolumeGuard`; acquire/release exactly once; released on completion, `stop()`, `start()`, error | by review, see "MediaPlayer review" below; device rows (volume restored, force-stop repair) | review + runtime |
| `stop()` stops everything and restores the volume as today | `stop()` halts intro/loop/unlock, then `releaseBaseline()`; idempotent (null fields + `holdsBaseline` flag) | review |
| AlertPreview: loop only, speed 1.0 | `AlertPreview(context)` builds `SirenPlayer(…, withIntro = false)`; `start()` resets speed to 1.0 and the preview never calls `progress`/`playUnlock` (`fs1_previewNeverChangesSpeedOrPlaysTheUnlockSound`) | PASS + review |
| Existing guarantees: D6 restore, process-death repair, P4 stop paths, idempotent stop | No `AlarmVolumeGuard` change; every raise goes through `holdBaseline()` (persisted before the volume changes); all existing state-machine / controller / guard / preview tests pass unchanged except 8 tests whose expected effect lists now include the new effects | PASS |

### MediaPlayer review (main thread, release on every path, no leaks)
- All players are created by `prepared()` on the main thread (every `SirenPort` call is main-thread, architecture §2),
  so their callbacks run on the main looper. `prepared()` releases the half-built player if anything throws.
- At most one of {siren (intro + loop), unlock} exists: `start()` calls `stopUnlock()` first, `playUnlock()` calls
  `stop()` first. So one `holdsBaseline` flag pairs each `AlarmVolumeGuard.acquire` with exactly one `release`.
- `start()`: loop prepare fails → `releaseBaseline()`; intro prepare / `setNextMediaPlayer` fails → intro released,
  loop alone; `start()` throws → `stop()` (all players + hold released).
- Intro completion (or error, which reports completion without an error listener) → intro released; the loop is
  started if `setNextMediaPlayer` did not start it; a loop that cannot start → `stop()`.
- `playUnlock()`: prepare fails → `releaseBaseline()`; `start()` throws → `stopUnlock()`; completion → `stopUnlock()`;
  error listener → `stopUnlock()` and returns true (no completion follows); `start()`/`stop()` → cut + released.
- Stale callbacks are ignored by identity checks (`intro === done`, `unlock === done`); a released MediaPlayer
  delivers no further events anyway.
- Loop safety net (review minor): the loop player's completion listener restarts it (`seekTo(0)` + `start()`, current
  speed re-applied) while it is still the current loop (identity-guarded), so a device that ignores `isLooping` after
  `setNextMediaPlayer` cannot silence the siren; a restart failure is logged and `stop()` still releases it.
- `halt()` = stop (IllegalStateException tolerated, e.g. error state) + release; never throws.

## Verify
- command: `bash tools/verify/local_verify.sh` (Git Bash, worktree root)
```
== unit tests: 428/428 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings        (all 7 = Gradle/AGP/dependency version notices)
== kotlin warnings: 0
BUILD SUCCESSFUL in 45s
```
- `bash tools/verify/design_audit.sh` → `== design audit: clean`

## Design system checklist (04 §8)
- No UI change, no colors, no strings.

## Localization checklist
- No strings changed. Voice per locale comes from `res/raw-ko/`, `res/raw-en/` (Lead assets); other locales fall back
  to `res/raw/` (no voice) through normal resource resolution.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Gapless intro → loop on real hardware (`setNextMediaPlayer` with a looping next player).
- Audible slow-down / pitch drop; devices that reject `PlaybackParams` stay at 1.0 (logged).
- Fanfare + voice in ko/en, no voice in ja/zh; alarm volume restored after the fanfare; force-stop repair.
- No fanfare on emergency / screen off / call / D1 exit.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1 — M18 owns that file)
| ID | Steps | Expected |
|---|---|---|
| FS1-R1 | App language ko, then en: open a Short until the siren starts | Voice intro once, then the wee-woo loop with no gap/click, looping |
| FS1-R2 | App language ja, then zh-Hans: same | Whoop intro (no voice), then the loop |
| FS1-R3 | Settings → Preview | Loop only, normal speed, 3 s, alarm volume restored |
| FS1-R4 | Unlock steps 20, siren running: walk | Each step makes the loop slower and lower (≈0.62× at the end); steps during the intro apply when the loop starts |
| FS1-R5 | Walk the last step after leaving Shorts (ko, en, ja) | Siren stops; fanfare + voice (ko/en) / fanfare only (ja); alarm slider back to the user's level afterwards |
| FS1-R6 | During a siren: emergency unlock; screen off; incoming call; "stop siren on exit" on + leave Shorts | Siren stops, no fanfare, alarm volume restored |
| FS1-R7 | Last step while still on Shorts with warning delay 0 / in the strict window | New siren starts and cuts the fanfare at once |
| FS1-R8 | Force-stop the app during the fanfare, reopen | Alarm volume repaired to the pre-siren level |
| FS1-R9 | Walk the last step (fanfare starts), then at once press power; repeat and receive a call during the fanfare | Fanfare stops immediately both times; alarm volume restored |

## Open questions / assumptions
1. **P4 residual — resolved (Lead decision, attempt 1b):** after the last step the state is no longer `Siren`, so a
   screen off or call during the ≤ 5 s fanfare emitted no `StopSiren`. Lead re-assigned `detect/ShortsHunterService.kt`
   for this change only: the screen-off handler and the call monitor's call-start callback now also call
   `siren.stop()` (idempotent; cuts the fanfare and releases `AlarmVolumeGuard`), after the normal event dispatch. No
   state-machine change. Runtime row FS1-R9.
2. Order on a step with steps left: `ShowOverlay` first, then `UpdateSiren` (the spec only says "also emit").
3. With the default 3 s warning, the D3 re-detect's next siren cuts the ko/en unlock voice (~4 s) when the user keeps
   watching — per the contract ("a new siren cuts it"). **Accepted by Lead.**
4. Between the siren's release and the fanfare's acquire the alarm volume is briefly restored to the baseline (same
   main-thread call, inaudible); this keeps one acquire/release pair per sound, as the spec asks.

## blocked_by
- none

## contract_change_request
- none
