# 01 — System Architecture

Kotlin, Jetpack Compose (app UI only), minSdk 26, compile/target 36 (D12). Package root `com.shortshunter.app`.
iOS app: `ios/` (Swift/SwiftUI, Screen Time API, D11) — see `docs/modules/M15_IOS.md`.

## 1. Component diagram

```
 AccessibilityEvent ──► ShortsHunterService (M07) ──UiNode──► ShortFormClassifier (M02, pure)
                           │  ShortsVisible/Gone                        │
                           ▼                                            │
  ScreenStateMonitor(M06) ─► AlertController (M07, pure) ◄── EnvPort (sleep window M06, call M06, clock)
  CallStateMonitor (M06) ──►   │ reduce()                    ◄── EmergencyLogPort (M04)
  StepSensor (M06) ── Step ──► │ AlertStateMachine (M03, pure)
                               │ effects
          ┌────────────┬───────┴──────┬────────────┬───────────┐
     VibrationPort  OverlayPort    SirenPort     StepPort    TimerPort
       (M05)          (M05)          (M05)        (M06)       (M07)

  SettingsRepository (M14, DataStore) ── Flow<AppSettings> ──► service (config cache) + UI (M17)

  v1: service events ─► VisibilityTracker (M16, pure: gates, throttle, re-check, checkpoint, FZ5 re-arm seed)
          ─► GoneFilter.onWindows over getWindows() (PiP Short = watching, same-app dialog keeps) ─► classifier
      AlertController.onTransition(prev, event, next, now) ──► StatsTracker (M13, pure) ── deltas ──► StatsRepository
                                                          └─► ServiceStatus (M16) ──► Home hero / preview gating (M17)
      60 s watch checkpoint (L3) while Shorts visible ──► StatsTracker.checkpoint ──► StatsRepository
      SirenPlayer / AlertPreview ── AlarmVolumeGuard (persisted STREAM_ALARM baseline, D6/P4)
      ScreenDumper (debug builds + opt-in only, D7)
      StatsRepository.today().watchMs + tracker.openSessionMs() ──► EnvPort.allowanceLeftMs() (D8)
      StatsRepository.days ──► Home / Stats screens (M17)
```

## 2. Threading

Single-threaded: **everything runs on the main looper.** Accessibility callbacks, sensor listener (registered
with a main `Handler`), broadcast receivers, timers (`Handler.postDelayed`). AlertController is not thread-safe
by design. The only off-main work: DataStore writes (coroutines on `Dispatchers.IO` internally) and debug dump
file writes (single-thread executor). Settings are consumed via a `@Volatile` cached `AppSettings` updated
from the Flow on the main dispatcher.

## 3. File ownership (v1, waves 4-8 — agents edit ONLY their files)

Paths under `app/src/main/java/com/shortshunter/app/` unless absolute; `res/` = `app/src/main/res/`;
`values*` = every locale dir of that file. Tests mirror main under `app/src/test/java/com/shortshunter/app/`.

| Module | Owned paths |
|---|---|
| Lead (M11, contracts) | `alert/AlertContracts.kt`, `detect/UiNode.kt`, `detect/TargetApps.kt`, Gradle files, `AndroidManifest.xml` (except delegated attributes below), `res/xml/**`, `res/raw*/siren*.wav`, `tools/sound/**`, `res/values*/strings.xml`, `tools/**`, `docs/**` except `docs/release/**`, `CLAUDE*.md`, `.agent-state/**` |
| M12 Design system & overlay v2 | `ui/theme/**`, `ui/components/**`, `effects/OverlayPresenter.kt`, `effects/AlertPreview.kt`, `effects/AlarmVolumeGuard.kt` (+ tests), `res/values*/strings_overlay.xml`, `res/values*/strings_components.xml`, `res/values*/themes.xml` (incl. `values-night`, `values-v31`), `res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi/**`; manifest attributes `android:icon`, `android:roundIcon`, `android:theme` only |
| M13 Stats | `stats/**`, tests `stats/**` |
| M14 Core logic v2 | `detect/ShortFormRules.kt`, `detect/ShortFormClassifier.kt`, `alert/AlertStateMachine.kt`, `settings/**`, tests `detect/ShortFormClassifierTest.kt`, `alert/AlertStateMachineTest.kt`, `settings/**` |
| M15 iOS | `ios/**` |
| M16 Integration v2 | `alert/AlertController.kt`, `alert/HandlerTimer.kt`, `detect/AccessibilityUiNode.kt`, `detect/ShortsHunterService.kt`, `detect/ScreenDumper.kt`, `detect/GoneFilter.kt`, `detect/ServiceStatus.kt`, `detect/VisibilityTracker.kt`, `detect/RearmPersistence.kt`, tests `alert/AlertControllerTest.kt`, `detect/GoneFilterTest.kt`, `detect/VisibilityTrackerTest.kt`; manifest `<service>` element only |
| M17 App UI v2 | `MainActivity.kt`, `ui/ads/**` (+ tests, FIX8), `ui/home/**`, `ui/onboarding/**`, `ui/settings/**`, `ui/stats/**`, `ui/Permissions.kt`, `res/values*/strings_onboarding.xml`, `res/values*/strings_home.xml`, `res/values*/strings_settings.xml`, `res/values*/strings_stats.xml` |
| M18 Localization + release docs | `res/values-ja/**`, `res/values-b+zh+Hans/**`, `res/values-b+zh+Hant/**` (translations of every string file), `docs/release/**` |
| Frozen since MVP (edit only via Lead re-assignment) | `env/**` (M06), `effects/SirenPlayer.kt`, `effects/VibrationController.kt` (M05) |
| Lead (repo hygiene) | `.gitattributes`, `.gitignore`, `app/proguard-rules.pro`, `tools/runtime/**` |

Locale dirs: `values/` + `values-ko/` belong to the module owning the file; `values-ja/`, `values-b+zh+Hans/`,
`values-b+zh+Hant/` belong to M18 (translations of every file) — the `values*` shorthand above means en + ko only.
Re-assignments for single changes: `stats/StatsTracker.kt` checkpoint → M16 (L3); `onb_activity_body` en/ko and the
iOS ja/zh catalog values → M18; FIX1/FIX2/FIX3 owners in `docs/modules/FIX1_FINAL_V1.md`, `FIX2_RUNTIME.md`, `FIX3_FINAL_V1_2.md`, `FIX6_PIP.md`.

## 4. Contracts (Lead-owned, frozen for the wave)

- `alert/AlertContracts.kt` — `AlertConfig`, `AlertEnv`, `AlertState`, `AlertSnapshot`, `AlertEvent`,
  `OverlayModel`, `AlertEffect`, `Transition`, ports `VibrationPort`, `SirenPort`, `OverlayPort`, `StepPort`,
  `TimerPort`, `EmergencyLogPort`, `EnvPort`. v2 (wave 4): D8 free time — `AlertConfig.dailyAllowanceMs`,
  `AlertEnv.allowanceLeftMs`, `AlertState.Allowed`, `AlertEvent.AllowanceElapsed`, `OverlayModel.AllowanceInfo`,
  `AlertEffect.ScheduleAllowanceEnd/CancelAllowanceEnd`, `EnvPort.allowanceLeftMs()` (default 0).
- `detect/UiNode.kt` — `UiNode`, `Box`. `detect/TargetApps.kt` — target package names (D9).
- `settings/AppSettings.kt` (M14) — field list fixed in the M14 spec; M16/M17 code against it.
- Stats API (M13 spec §API) — M16/M17 code against it.

Need a contract change? Put it in the report's `contract_change_request`; do not edit.

## 5. Tiers (verification)

| Tier | Rule | Verified in sandbox |
|---|---|---|
| pure | no `android.*`/`androidx.*`/`kotlinx.*` imports | compile + unit tests |
| android | `android.*` imports only | compile vs android.jar 35 |
| androidx | any `androidx.*` / `kotlinx.*` import | NO — local Gradle only |

Since wave 4 the local Gradle build (`tools/verify/local_verify.sh`) compiles and lints **every** tier and runs all
unit tests; it is the authoritative gate. `verify.sh` is MVP history only: several v1 tests import kotlinx/Android
types, so its pure tier no longer compiles.
Design consequence (unchanged): keep logic in the pure tier with JUnit tests; Android adapters thin; androidx only
in persistence, service wiring and UI. Device behavior stays runtime-only (CLAUDE_CODE_TODO + runtime test plan).

## 6. Event pipeline in the service (M07, v1: M16, FIX1/FIX2/FIX6)

Bookkeeping (last emitted result, re-check flag, throttle, checkpoint scheduling, screen-on state, settings-loaded
gate) lives in the pure `detect/VisibilityTracker.kt`; decisions in the pure `detect/GoneFilter.kt`.

1. Gates: nothing is classified while the screen is off (A3) or before the first settings emission (A6); after
   (re)connect one classification runs once settings are loaded (L-R4).
2. `onAccessibilityEvent` from a non-target package: only `TYPE_WINDOW_STATE_CHANGED` matters — system UI / IME /
   own overlay → IGNORE; own MainActivity → GONE_NOW (ShortsGone); anything else → RECHECK while Shorts is visible
   (immediate classification + 300 ms follow-up; L1/L2).
3. Target package events: throttled classification (≤ 1 per 300 ms, trailing).
4. Classification (`GoneFilter.onWindows`, FIX2 L-R3) over `getWindows()` (flagRetrieveInteractiveWindows):
   Shorts visible ⇔ some TYPE_APPLICATION window of an enabled target (picture-in-picture included, FIX6 L-P1) whose
   root classifies (`ShortFormClassifier`; TikTok = whole app). A same-app window smaller than 90 % of the screen in
   both dimensions that is not Shorts keeps the last result unless another app's window is listed (modal dialogs
   hide the window behind them; L-R2). A target PiP window that does not classify keeps the last result (L-P1). A re-check that sees only an app window with an unreadable package → Gone;
   system/IME/overlay-only lists (shade, power menu) → Keep. Empty list → fallback to `rootInActiveWindow`
   (`onActiveRoot`). Other apps' windows: only type, PiP flag and package are read (P2); roots fetched with
   `getRoot(0)` on API 33+.
   `TYPE_WINDOWS_CHANGED` (e.g. a PiP window closed) schedules the throttled classification while Shorts is visible
   (L-P2).
5. Emit `ShortsVisible`/`ShortsGone` to the controller only when the boolean changes.
6. A port throwing must not skip later effects: AlertController catches + logs per effect and continues.
7. `onTransition` feeds StatsTracker + ServiceStatus; a 60 s checkpoint records watch time while Shorts is visible
   (L3); free time is 0 until stats are loaded (fail-closed); the strict window is re-seeded from the emergency log
   after a reconnect (A11); `AlarmVolumeGuard.restorePending` runs on connect (A2).
   The re-arm is persisted (FZ5, `RearmPersistence`, `rearm_guard` prefs) and re-applied only to the first
   post-connect classification inside one strict window; teardown must not clear it; a real screen off clears it.
