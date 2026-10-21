# M03 — Alert state machine (pure tier)

## Goal
A pure reducer implementing the alert flow and every exception from `00_PROJECT_OVERVIEW.md` (E1-E6, D1, D3).

## Owned files
- `alert/AlertStateMachine.kt`
- test `alert/AlertStateMachineTest.kt`

## Inputs (read-only)
`alert/AlertContracts.kt`.

## API (exact)
```kotlin
object AlertStateMachine {
    fun reduce(s: AlertSnapshot, e: AlertEvent, env: AlertEnv, cfg: AlertConfig): Transition
}
```
Pure: no clocks, no randomness, no I/O. Never throws.

## Definitions
- `left = max(0, cfg.emergencyDailyLimit - env.emergencyUsedToday)`
- `secs = ceil(cfg.warningDelayMs / 1000)` as Int
- **stop(state)** effects:
  Idle → `[]`; Warning → `[CancelWarning, CancelVibration, HideOverlay]`;
  Siren → `[StopSiren, StopSteps, CancelVibration, HideOverlay]`; SleepAlert → `[CancelVibration, HideOverlay]`
- **enterSiren** → if `!env.stepsAvailable` (E6, contract change 2026-10-21): state Idle, `rearmRequired = true`, effects `[ShowOverlay(StepsUnavailableHint)]` (never start a siren that cannot be walked off). Else state `Siren(cfg.unlockSteps)`, effects `[StartSiren(cfg.sirenVolume), ShowOverlay(Siren(cfg.unlockSteps, left)), StartSteps]`
- **detect(s)** (= what happens when Shorts is seen while Idle), evaluated on a snapshot with `shortsVisible=true`:
  1. `rearmRequired` → stay Idle, `[]`
  2. `env.inSleepWindow` → `SleepAlert`, `[Vibrate(n), ShowOverlay(Sleep)]`
  3. `env.nowMs < strictUntilMs` → `[Vibrate(n)] + enterSiren`
  4. `cfg.warningDelayMs <= 0` → `[Vibrate(n)] + enterSiren`
  5. else → `Warning(nowMs + delay)`, `[Vibrate(n), ShowOverlay(Warning(secs)), ScheduleWarning(delay)]`
  (n = `cfg.vibrationCount`)

## Transition table
**Global first (E1/E2):**
- `ScreenOff` → Idle, `shortsVisible=false`, effects `stop(state)`. (rearm cleared since FIX1 L-A1, strict unchanged)
- `CallStarted` → Idle, effects `stop(state)`.
- Any event while `env.inCall` → Idle, effects `stop(state)`; additionally `ShortsVisible` sets `shortsVisible=true`,
  `ShortsGone` sets `shortsVisible=false, rearmRequired=false`.

**Then by state:**

| State | Event | Result |
|---|---|---|
| any | ShortsGone | `shortsVisible=false`, `rearmRequired=false`, then per-state row below |
| Idle | ShortsVisible | detect(s) (duplicates allowed — controller re-dispatches after a call ends) |
| Idle | other | no-op |
| Warning | ShortsGone | Idle, `stop(Warning)` |
| Warning | WarningElapsed | `env.inSleepWindow` → SleepAlert `[ShowOverlay(Sleep)]`; else enterSiren |
| Warning | ShortsVisible / other | no-op |
| Siren | Step | `rem = stepsRemaining-1`; `rem>0` → `Siren(rem)` `[ShowOverlay(Siren(rem,left))]`; `rem<=0` → `stop(Siren)` then if `shortsVisible` → append detect(s) result (D3) else Idle |
| Siren | ShortsGone | `cfg.stopSirenOnExit` → Idle `stop(Siren)`; else stay, `[]` (D1) |
| Siren | ShortsVisible | `shortsVisible=true`, `[]` |
| Siren | EmergencyUnlock | `left > 0` → Idle, `stop(Siren) + [RecordEmergency(nowMs)]`, `strictUntilMs = nowMs + cfg.strictWindowMs`, `rearmRequired = shortsVisible`; `left == 0` → stay, `[EmergencyRejected]` |
| Siren | StepsUnavailable | Idle, `stop(Siren) + [ShowOverlay(StepsUnavailableHint)]`, `rearmRequired = shortsVisible` (E6, not recorded) |
| Siren | WarningElapsed | no-op (stale timer) |
| SleepAlert | ShortsGone | Idle, `stop(SleepAlert)` |
| SleepAlert | other | no-op |

"no-op" = same snapshot (except `shortsVisible` bookkeeping for ShortsVisible/ShortsGone), empty effects.
EmergencyUnlock outside Siren = no-op (no record).

## Acceptance criteria (each = ≥1 unit test)
- AC1 Happy path: Idle → ShortsVisible → Warning (effects exact order) → WarningElapsed → Siren → N Steps → Idle.
- AC2 ShortsGone during Warning cancels (CancelWarning, CancelVibration, HideOverlay).
- AC3 D1 both ways: `stopSirenOnExit=false` siren persists on ShortsGone and still unlocks by steps; `true` stops.
- AC4 D3: steps completed while still visible → Warning again; completed after ShortsGone → Idle.
- AC5 E1 ScreenOff from every state → Idle + correct stop effects; shortsVisible false.
- AC6 E2 CallStarted and `env.inCall` with any event → Idle; ShortsVisible ignored while in call; after call (inCall=false) a ShortsVisible starts Warning.
- AC7 E3 sleep: detect → SleepAlert (vibrate + Sleep overlay, no siren); Warning elapsing inside sleep → SleepAlert; ShortsGone clears.
- AC8 E4 emergency: allowed under limit (record, strict window set, rearm when visible); rejected at limit; strict window → next detection goes straight to siren; after window expires → Warning again.
- AC9 rearm: after emergency while visible, ShortsVisible ignored until ShortsGone.
- AC10 E6 StepsUnavailable → Idle, not recorded, rearm, hint overlay shown last. AC10b `env.stepsAvailable=false` at every siren entry (WarningElapsed, strict window, delay 0, D3 re-detect) → Idle + rearm + `[…, ShowOverlay(StepsUnavailableHint)]`, no StartSiren.
- AC11 `warningDelayMs=0` → straight to siren with Vibrate.
- AC12 Overlay models carry correct `stepsRemaining` / `emergencyLeft` / `seconds` (e.g. 2500 ms → 3).
- AC13 Stale WarningElapsed in Idle/Siren is a no-op.

## v1 note (FIX1 L-A1, 2026-10-21)
ScreenOff now also clears `rearmRequired` (strict window unchanged), restoring the invariant `rearmRequired ⇒
shortsVisible`; see `docs/modules/FIX1_FINAL_V1.md`.
