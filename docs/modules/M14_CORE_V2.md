# M14 — Core logic v2: classifier, state machine, settings (pure tier + DataStore)

Wave 5. Goals: G1 (F3 TikTok, F4 free time, F6 vibration off), G5, G6. Decisions: D8, D9 (`00_PROJECT_OVERVIEW.md`).

## Owned files
- `detect/ShortFormRules.kt`, `detect/ShortFormClassifier.kt`, test `detect/ShortFormClassifierTest.kt`
- `alert/AlertStateMachine.kt`, test `alert/AlertStateMachineTest.kt`
- `settings/AppSettings.kt`, `settings/EmergencyLog.kt`, `settings/SettingsRepository.kt`,
  `settings/EmergencyLogRepository.kt`, tests `settings/*Test.kt`

## Inputs (read-only)
`alert/AlertContracts.kt` (v2: read the D8 additions), `detect/UiNode.kt`, `detect/TargetApps.kt`.
`AlertStateMachine.kt` currently contains a Lead seam (`is AlertState.Allowed -> noOp(base)` and
`is AlertState.Allowed -> listOf(CancelAllowanceEnd)` in `stop`) — replace it with the real D8 behavior below.

## 1. Classifier (D9)
```kotlin
data class ShortFormRule(
    val markerIds: Set<String>,
    val minHeightFraction: Float = 0.6f,
    /** D9: every screen of the package counts as short-form (no marker search). */
    val wholeApp: Boolean = false,
)
```
- `ShortFormRules.YOUTUBE`/`INSTAGRAM` become aliases of `TargetApps.YOUTUBE`/`INSTAGRAM`.
- `ShortFormRules.DEFAULT` = existing YouTube + Instagram rules + one `ShortFormRule(emptySet(), wholeApp = true)`
  for every package in `TargetApps.TIKTOK`.
- `isShortForm`: if the rule is `wholeApp` → `true` without visiting any node (call no `child()`); otherwise unchanged.

## 2. State machine D8 (free time)
Detection order in `detect()` (Idle + ShortsVisible, D3 re-detect, and after AllowanceElapsed):
`rearmRequired → sleep window → strict → free time → zero delay → warning`.
- Free time branch when `env.allowanceLeftMs > 0`:
  `state = Allowed(untilMs = now + left)`, effects `[ShowOverlay(AllowanceInfo(ceil(left / 60_000))), ScheduleAllowanceEnd(left)]`.
  No vibration, no warning (free time is not shamed).
- `Allowed` rows:
  - `ShortsGone` → Idle, effects `stop(Allowed)` = `[CancelAllowanceEnd, HideOverlay]`.
  - `AllowanceElapsed` → run `detect()` from Idle with `allowanceLeftMs` forced to 0 (sleep window may now apply;
    strict cannot because strict skips free time). Effects = whatever `detect()` returns (vibrate + warning, etc.).
    FIX1 L-A4: if `env.allowanceLeftMs >= 1 000` (a new local day began) detection runs with that new free time
    (re-enters Allowed, or SleepAlert inside the sleep window).
  - `ShortsVisible`, `Step`, `EmergencyUnlock`, `StepsUnavailable`, `WarningElapsed` → no-op.
  - Global rows (ScreenOff, CallStarted, in-call) already use `stop(state)` → must include the Allowed teardown.
- `AllowanceElapsed` in any other state → no-op (stale timer).
- `minutesLeft` = `ceil(left / 60_000.0)` saturating, ≥ 1 when left > 0.

## 3. Settings v2
`AppSettings` new fields (append at the end of the constructor, keep existing order/defaults):
```kotlin
val tiktokEnabled: Boolean = true,      // D9
val dailyAllowanceMin: Int = 0,         // 0..120, D8 (0 = off)
```
- `VIBRATION_RANGE` becomes `0..10` (0 = vibration off, F6); `ALLOWANCE_RANGE = 0..120` (UI step 5).
- `normalized()` coerces `dailyAllowanceMin` into `ALLOWANCE_RANGE`.
- `toAlertConfig()` maps `dailyAllowanceMs = dailyAllowanceMin * 60_000L`.
- `enabledPackages()` adds every `TargetApps.TIKTOK` package when `tiktokEnabled`. `PKG_YOUTUBE`/`PKG_INSTAGRAM`
  become aliases of `TargetApps` constants.
- `SettingsRepository` persists the two new keys (`tiktok_enabled`, `daily_allowance_min`); old installs read defaults.

## 4. Emergency log fail-closed (F1, FINAL MVP minor)
`EmergencyLogRepository`:
- add `val loaded: StateFlow<Boolean>` (true once the initial DataStore read finished, also on read failure).
- `usedToday(nowMs)` returns `Int.MAX_VALUE` while not loaded (no emergency unlock can be granted on unknown
  history), otherwise the real count. KDoc must state this. UI must display counts from `entries`, not from
  `usedToday` (M17 note).
- Pure helper for testability: `EmergencyLog.usedTodayOrLocked(entries, loaded, nowMs, zone): Int`.

## Acceptance criteria
- AC1 TikTok: every `TargetApps.TIKTOK` package → `isShortForm` true for any tree, with zero `child()` calls (fake counts).
- AC2 YouTube/Instagram behavior unchanged (all MVP classifier tests still pass).
- AC3 Idle + ShortsVisible with `allowanceLeftMs = 90_000` → `Allowed(now + 90_000)`, effects exactly
  `[ShowOverlay(AllowanceInfo(2)), ScheduleAllowanceEnd(90_000)]`.
- AC4 Allowed + ShortsGone → Idle, `[CancelAllowanceEnd, HideOverlay]`, `shortsVisible = false`.
- AC5 Allowed + AllowanceElapsed → Warning with the normal warning effects (vibrate, warning overlay, schedule);
  inside the sleep window → SleepAlert instead; with `warningDelayMs = 0` → Siren (or E6 hint if steps unavailable).
- AC6 Strict mode (`now < strictUntilMs`) ignores free time → siren immediately. Sleep window beats free time.
  `rearmRequired` beats everything (no effects).
- AC7 ScreenOff / CallStarted / in-call from Allowed → Idle with `[CancelAllowanceEnd, HideOverlay]`.
- AC8 Stale AllowanceElapsed in Idle/Warning/Siren/SleepAlert → no-op.
- AC9 D3 after a step unlock with `allowanceLeftMs > 0` → Allowed (free time still left is honored); with 0 → Warning.
- AC10 AppSettings: new defaults, ranges, `normalized()`, `toAlertConfig()` (allowance ms), `enabledPackages()` with
  TikTok on/off, vibration 0 allowed — unit tests.
- AC11 Emergency log: `usedTodayOrLocked` returns `Int.MAX_VALUE` when not loaded, count when loaded — unit tests.
- AC12 All existing tests still pass (update only the ones whose expectation D8/F6 intentionally changes, e.g.
  vibration 0 now valid; say which in the report). `local_verify.sh` green.

## Out of scope
Controller/service wiring (M16), UI (M17), stats (M13).
