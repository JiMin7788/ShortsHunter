# 01 — System Architecture

Kotlin, Jetpack Compose (app UI only), minSdk 26, compile/target 35. Package root `com.shortshunter.app`.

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

  SettingsRepository (M04, DataStore) ── Flow<AppSettings> ──► service (config cache) + UI (M08/M09)
```

## 2. Threading

Single-threaded: **everything runs on the main looper.** Accessibility callbacks, sensor listener (registered
with a main `Handler`), broadcast receivers, timers (`Handler.postDelayed`). AlertController is not thread-safe
by design. The only off-main work: DataStore writes (coroutines on `Dispatchers.IO` internally) and debug dump
file writes (single-thread executor). Settings are consumed via a `@Volatile` cached `AppSettings` updated
from the Flow on the main dispatcher.

## 3. File ownership (agents edit ONLY their files)

| Module | Owned paths (under `app/src/main/java/com/shortshunter/app/` unless absolute) |
|---|---|
| Lead (contracts, M01) | `alert/AlertContracts.kt`, `detect/UiNode.kt`, Gradle files, `AndroidManifest.xml`, `res/xml/accessibility_service_config.xml`, `res/raw/siren.wav`, `res/values/strings.xml`, `tools/verify/**`, `docs/**`, `CLAUDE*.md` |
| M02 Classifier | `detect/ShortFormRules.kt`, `detect/ShortFormClassifier.kt`, `app/src/test/.../detect/ShortFormClassifierTest.kt` |
| M03 State machine | `alert/AlertStateMachine.kt`, `app/src/test/.../alert/AlertStateMachineTest.kt` |
| M04 Settings | `settings/AppSettings.kt`, `settings/EmergencyLog.kt`, `settings/SettingsRepository.kt`, `settings/EmergencyLogRepository.kt`, tests `settings/*Test.kt` |
| M05 Effects | `effects/VibrationController.kt`, `effects/SirenPlayer.kt`, `effects/OverlayPresenter.kt`, `res/values/strings_overlay.xml` |
| M06 Env & steps | `env/SleepWindow.kt`, `env/ScreenStateMonitor.kt`, `env/CallStateMonitor.kt`, `env/StepSensor.kt`, test `env/SleepWindowTest.kt` |
| M07 Integration | `alert/AlertController.kt`, `alert/HandlerTimer.kt`, `detect/AccessibilityUiNode.kt`, `detect/ShortsHunterService.kt`, `detect/ScreenDumper.kt`, delete-by-stub `detect/ScreenDumpService.kt`, test `alert/AlertControllerTest.kt`; may edit manifest `<service>` block only |
| M08 Settings UI | `ui/settings/SettingsScreen.kt`, `res/values/strings_settings.xml` |
| M09 Onboarding/Home | `MainActivity.kt`, `ui/onboarding/OnboardingScreen.kt`, `ui/home/HomeScreen.kt`, `ui/Permissions.kt`, `res/values/strings_onboarding.xml` |
| M10 Release docs | `docs/release/**` |

Test paths mirror main: `app/src/test/java/com/shortshunter/app/<pkg>/`.

## 4. Contracts (Lead-owned, frozen for the wave)

- `alert/AlertContracts.kt` — `AlertConfig`, `AlertEnv`, `AlertState`, `AlertSnapshot`, `AlertEvent`,
  `OverlayModel`, `AlertEffect`, `Transition`, ports `VibrationPort`, `SirenPort`, `OverlayPort`, `StepPort`,
  `TimerPort`, `EmergencyLogPort`, `EnvPort`.
- `detect/UiNode.kt` — `UiNode`, `Box`.
- `settings/AppSettings.kt` (M04) — field list fixed in M04 spec; M07/M08/M09 code against it.

Need a contract change? Put it in the report's `contract_change_request`; do not edit.

## 5. Tiers (verification)

| Tier | Rule | Verified in sandbox |
|---|---|---|
| pure | no `android.*`/`androidx.*`/`kotlinx.*` imports | compile + unit tests |
| android | `android.*` imports only | compile vs android.jar 35 |
| androidx | any `androidx.*` / `kotlinx.*` import | NO — local Gradle only |

Design consequence: keep logic in the pure tier; Android adapters thin; androidx only in settings persistence,
service wiring, and UI.

## 6. Event pipeline in the service (M07)

1. `onAccessibilityEvent`: `pkg !in enabledTargets` → if event is `TYPE_WINDOW_STATE_CHANGED` from a
   non-target, non-system-UI package → classify as not visible (ShortsGone); return.
2. Target package: throttle classification to ≤1 per 300 ms (trailing). `rootInActiveWindow` → `AccessibilityUiNode`
   → `ShortFormClassifier.isShortForm(pkg, node)`.
3. Emit `ShortsVisible`/`ShortsGone` to controller only when the boolean changes.
4. These never emit ShortsGone: System UI (`com.android.systemui`, notification shade over Shorts); the current
   keyboard package (from `Settings.Secure.DEFAULT_INPUT_METHOD`, e.g. typing a comment on Shorts); our own package
   EXCEPT when the event class is our `MainActivity` (opening ShortsHunter = leaving Shorts; overlay windows stay exempt).
5. A port throwing must not skip later effects: AlertController catches + logs per effect and continues.
