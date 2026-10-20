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

  v1: service events ─► GoneFilter (M16, pure: IGNORE / GONE_NOW / RECHECK; Keep / Gone / Classify) ─► classifier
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
| Lead (M11, contracts) | `alert/AlertContracts.kt`, `detect/UiNode.kt`, `detect/TargetApps.kt`, Gradle files, `AndroidManifest.xml` (except delegated attributes below), `res/xml/**`, `res/raw/siren.wav`, `res/values*/strings.xml`, `tools/**`, `docs/**` except `docs/release/**`, `CLAUDE*.md`, `.agent-state/**` |
| M12 Design system & overlay v2 | `ui/theme/**`, `ui/components/**`, `effects/OverlayPresenter.kt`, `effects/AlertPreview.kt`, `res/values*/strings_overlay.xml`, `res/values*/strings_components.xml`, `res/values*/themes.xml` (incl. `values-night`, `values-v31`), `res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi/**`; manifest attributes `android:icon`, `android:roundIcon`, `android:theme` only |
| M13 Stats | `stats/**`, tests `stats/**` |
| M14 Core logic v2 | `detect/ShortFormRules.kt`, `detect/ShortFormClassifier.kt`, `alert/AlertStateMachine.kt`, `settings/**`, tests `detect/ShortFormClassifierTest.kt`, `alert/AlertStateMachineTest.kt`, `settings/**` |
| M15 iOS | `ios/**` |
| M16 Integration v2 | `alert/AlertController.kt`, `alert/HandlerTimer.kt`, `detect/AccessibilityUiNode.kt`, `detect/ShortsHunterService.kt`, `detect/ScreenDumper.kt`, `detect/GoneFilter.kt`, `detect/ServiceStatus.kt`, tests `alert/AlertControllerTest.kt`, `detect/GoneFilterTest.kt`; manifest `<service>` element only |
| M17 App UI v2 | `MainActivity.kt`, `ui/home/**`, `ui/onboarding/**`, `ui/settings/**`, `ui/stats/**`, `ui/Permissions.kt`, `res/values*/strings_onboarding.xml`, `res/values*/strings_home.xml`, `res/values*/strings_settings.xml`, `res/values*/strings_stats.xml` |
| M18 Localization + release docs | `res/values-ja/**`, `res/values-b+zh+Hans/**`, `res/values-b+zh+Hant/**` (translations of every string file), `docs/release/**` |
| Frozen since MVP (edit only via Lead re-assignment) | `env/**` (M06), `effects/SirenPlayer.kt`, `effects/VibrationController.kt` (M05) |
| Lead (repo hygiene) | `.gitattributes`, `.gitignore`, `app/proguard-rules.pro`, `tools/runtime/**` |

Locale dirs: `values/` + `values-ko/` belong to the module owning the file; `values-ja/`, `values-b+zh+Hans/`,
`values-b+zh+Hant/` belong to M18 (translations of every file) — the `values*` shorthand above means en + ko only.
Re-assignments for single changes: `stats/StatsTracker.kt` checkpoint → M16 (L3); `onb_activity_body` en/ko and the
iOS ja/zh catalog values → M18; FIX1 owners in `docs/modules/FIX1_FINAL_V1.md`.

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

## 6. Event pipeline in the service (M07, v1: M16)

1. `onAccessibilityEvent`: `pkg !in enabledTargets` → for `TYPE_WINDOW_STATE_CHANGED` only, `GoneFilter`
   decides: system UI / IME / own overlay → IGNORE; own MainActivity → GONE_NOW (ShortsGone); anything else →
   RECHECK while Shorts is visible (immediate classification of the active window + 300 ms follow-up; L1/L2:
   only Gone or the follow-up clear the pending flag, a null root on the follow-up = Gone); return.
2. Target package: throttle classification to ≤1 per 300 ms (trailing). `rootInActiveWindow` → `AccessibilityUiNode`
   → `ShortFormClassifier.isShortForm(pkg, node)`.
3. Emit `ShortsVisible`/`ShortsGone` to controller only when the boolean changes.
4. These never emit ShortsGone: System UI (`com.android.systemui`, notification shade over Shorts); the current
   keyboard package (from `Settings.Secure.DEFAULT_INPUT_METHOD`, e.g. typing a comment on Shorts); our own package
   EXCEPT when the event class is our `MainActivity` (opening ShortsHunter = leaving Shorts; overlay windows stay exempt).
5. A port throwing must not skip later effects: AlertController catches + logs per effect and continues.
6. v1: `onTransition` feeds StatsTracker + ServiceStatus; a 60 s checkpoint records watch time while Shorts is
   visible (L3); free time (`EnvPort.allowanceLeftMs`) is 0 until stats are loaded (fail-closed).
