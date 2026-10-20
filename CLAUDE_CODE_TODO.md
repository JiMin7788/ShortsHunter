# CLAUDE_CODE_TODO — sandbox-blocked handoff

Items the cloud sandbox could not do. Format: `- [ ] <what> — <why> — <path / command>`. Remove only when confirmed done.

## File deletions
<!-- append -->

## Build + test (local Gradle)
Local toolchain (2026-10-21): JDK 21 at `%USERPROFILE%\.jdks\jdk-21.0.12.1+1` (Gradle 8.11.1 cannot run on the system JDK 24/25), SDK at `%LOCALAPPDATA%\Android\Sdk`, `local.properties` created.
Run: `$env:JAVA_HOME="$env:USERPROFILE\.jdks\jdk-21.0.12.1+1"; .\gradlew.bat testDebugUnitTest assembleDebug lintDebug`
Confirmed 2026-10-21: build OK, 100/100 unit tests, 0 Kotlin warnings, lint 0 errors / 16 warnings (dependency-version notices + DataExtractionRules), no NewApi.
<!-- append -->

## Data / assets
- [ ] Confirm Shorts/Reels marker IDs from real dumps (M02 PROVISIONAL) — needs the user's phone — enable debug dump, `adb pull /sdcard/Android/data/com.shortshunter.app/files/dumps`
<!-- append -->

## Runtime checks (device, human-gated)
- [ ] Final-review minor: false ShortsGone from floating windows of other apps (Samsung Edge panel, chat heads) or if `DEFAULT_INPUT_METHOD` is unreadable — needs device; if seen, exempt by window type (`AccessibilityWindowInfo.TYPE_INPUT_METHOD` / non-application windows) — `detect/ShortsHunterService.kt`
- [ ] E6: deny ACTIVITY_RECOGNITION → Shorts gives warning then the gray "걸음 센서를 쓸 수 없어요" card, no siren; leaving Shorts re-arms — needs device
- [ ] Execute `docs/release/runtime_test_plan.md` on the user's phone — needs device
- [ ] M06 CallStateMonitor: real incoming/outgoing + VoIP call fires onChange(true/false) on API 31+ listener path (and <31 poll path if a device is available) — needs device + real call — `app/src/main/java/com/shortshunter/app/env/CallStateMonitor.kt`
- [ ] M06 ScreenStateMonitor: screen off/on broadcasts received while service running; no leaked receiver after stop() — needs device — `app/src/main/java/com/shortshunter/app/env/ScreenStateMonitor.kt`
- [ ] M06 StepSensor: step detector fires once per step on Samsung device; start() returns false with ACTIVITY_RECOGNITION denied — needs device sensor — `app/src/main/java/com/shortshunter/app/env/StepSensor.kt`
- [ ] M05 SirenPlayer: siren audible in silent/vibrate mode via STREAM_ALARM; alarm volume restored after stop() and after a forced start failure; double start/stop safe — needs device audio — `app/src/main/java/com/shortshunter/app/effects/SirenPlayer.kt`
- [ ] M05 OverlayPresenter: card drawn over YouTube Shorts/Instagram Reels; touches below the card reach the app (P4); Warning countdown ticks to 0, Siren flashes every 500 ms, update-in-place without flicker; no leaked window after hide() — needs device + accessibility service — `app/src/main/java/com/shortshunter/app/effects/OverlayPresenter.kt`
- [ ] M05 VibrationController: 250/150 ms pulses felt on API 31+ (VibratorManager + USAGE_ALARM on 33+) and, if available, an API 26-30 device — needs device vibrator — `app/src/main/java/com/shortshunter/app/effects/VibrationController.kt`
- [ ] M05 OverlayPresenter StepsUnavailableHint: gray card shown ~3 s then auto-hides; a Siren/Warning show() within 3 s is not hidden by the stale timer — needs device — `app/src/main/java/com/shortshunter/app/effects/OverlayPresenter.kt`
- [ ] M04 SettingsRepository: change a setting, kill app, relaunch → value persisted; fresh install → defaults — needs device/DataStore runtime — `app/src/main/java/com/shortshunter/app/settings/SettingsRepository.kt`
- [ ] M04 EmergencyLogRepository: record() → usedToday() increments immediately; survives process restart; resets after local midnight — needs device/DataStore runtime — `app/src/main/java/com/shortshunter/app/settings/EmergencyLogRepository.kt`
- [ ] M07 ShortsHunterService pipeline: open Shorts → warning → siren after delay; swipe to home/other app → ShortsGone (warning cancels; siren continues per D1); pull notification shade over Shorts → no ShortsGone; open keyboard (comment box) on Shorts → no ShortsGone; open ShortsHunter MainActivity → ShortsGone while overlay windows do not; per-app toggle off → no trigger; classification ≤1 per 300 ms during scroll — needs device + accessibility service — `app/src/main/java/com/shortshunter/app/detect/ShortsHunterService.kt`
- [ ] M07 ShortsHunterService teardown + exceptions: screen off / incoming call stop siren and restore alarm volume; call end while on Shorts re-triggers; disabling the service in Accessibility settings during a siren leaves no overlay, no sound, no sensor listener — needs device — same file
- [ ] M07 debug dump: debug build + debugDump on → files in `files/dumps` identical in format to old ScreenDumpService; release build never dumps (D7) — needs device — `app/src/main/java/com/shortshunter/app/detect/ScreenDumper.kt`
- [ ] M07 HandlerTimer + AccessibilityUiNode runtime behavior (warning delay fires once; classifier sees real node tree/bounds) — needs device — `app/src/main/java/com/shortshunter/app/alert/HandlerTimer.kt`, `app/src/main/java/com/shortshunter/app/detect/AccessibilityUiNode.kt`
- [ ] M09 onboarding/home runtime: fresh install → onboarding; step 2 "다음" disabled until service enabled, status flips 켜짐 on return (resumeTick); ACTIVITY_RECOGNITION dialog on API 29+, deny → warning + "앱 설정에서 허용하기"; battery settings screen opens on Samsung; 시작하기 → Home and survives relaunch; Home cards refresh on resume; 온보딩 다시 보기 → onboarding; Home ⇄ Settings incl. system back — needs device — `app/src/main/java/com/shortshunter/app/{MainActivity.kt,ui/onboarding/OnboardingScreen.kt,ui/home/HomeScreen.kt}`
- [ ] M14 SettingsRepository v2 upgrade: install the MVP build, change settings, install the v1 build over it → old values kept, `tiktok_enabled` reads on, `daily_allowance_min` reads 0; change both, kill app, relaunch → persisted — needs device/DataStore file — `app/src/main/java/com/shortshunter/app/settings/SettingsRepository.kt`
- [ ] M14 EmergencyLogRepository fail-closed: cold start straight into a siren → emergency button rejected only until `loaded` flips (normally well under 1 s), then accepted while under 3/day; count survives process restart — needs device/DataStore runtime — `app/src/main/java/com/shortshunter/app/settings/EmergencyLogRepository.kt`
- [ ] M14 TikTok whole app (D9; live from the M14 merge via the current service, toggle UI with M17): each installed TikTok-family app (`TargetApps.TIKTOK`) with the toggle on → any screen starts the flow; toggle off → nothing; leaving to the launcher → ShortsGone — needs device + TikTok apps — `app/src/main/java/com/shortshunter/app/detect/ShortFormRules.kt`
<!-- append -->

## iOS (Mac required)
M15 (wave 5). Core package verified on Windows/WSL (Swift 6.4.1 Linux: `swift test` → 58 tests, 0 failures). Everything below needs macOS + Xcode 16+ (and a device for runtime checks).
- [ ] Generate the Xcode project — no macOS/XcodeGen on Windows — `brew install xcodegen && cd ios && xcodegen generate`; confirm Project → Info → Localizations lists en, ko, ja, zh-Hans, zh-Hant (add missing ones with +, see `ios/README.md` step 5)
- [ ] Build every target (ShortsHunter, ShieldConfigurationExtension, ShieldActionExtension, ActivityMonitorExtension) with 0 errors; note warnings in the M15 report — no Xcode/iOS SDK here (all iOS-framework code is UNVERIFIED) — `cd ios && xcodebuild -project ShortsHunter.xcodeproj -scheme ShortsHunter -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build`
- [ ] Run core tests on macOS too — Linux run done; confirm with Apple Foundation — `cd ios/ShortsHunterCore && swift test`
- [ ] Signing: set the Team on all 4 targets; App Group `group.com.shortshunter.app` and Family Controls / Time Sensitive capabilities registered — needs Apple developer account — Xcode → Signing & Capabilities
- [ ] Device: Screen Time authorization (`.individual`) prompt, deny → onboarding blocks at step 2; approve → continue — needs iPhone — `ios/ShortsHunter/ScreenTimeController.swift`, `OnboardingView.swift`
- [ ] Device: FamilyActivityPicker selection persists (App Group) and Settings shows system app labels — needs iPhone — `ios/ShortsHunter/SettingsView.swift`, `ios/Shared/ScreenTimeAdapters.swift` (`SelectionCodec`)
- [ ] Device: threshold callbacks — free time 2+ min → warning notification 1 min before (`eventWillReachThresholdWarning`), then shield + siren notification at the threshold; free time 0 → shield right after setup — needs iPhone + real app usage — `ios/ActivityMonitor/HunterActivityMonitor.swift`
- [ ] Device: threshold restarts count from "now" (grant = N more minutes, no immediate fire) on iOS 17.4+ (`includesPastActivity: false`) and on iOS 16/17.0-17.3 (old initializer) — semantics differ by OS version, needs devices — `ActivityScheduler.makeEvent`
- [ ] Device: shield card shows siren copy in the alert palette (red, white text, figure.walk symbol), "Emergency unlock (n left)" hidden when 0 left — needs iPhone — `ios/ShieldConfiguration/ShieldConfigurationProvider.swift`
- [ ] Device: shield primary button posts "Walk to unlock" notification and closes the app; tapping it opens the walking screen — needs iPhone — `ios/ShieldAction/ShieldActionHandler.swift`, `ShortsHunterApp.swift` (`NotificationRouter`)
- [ ] Device: siren notification plays `siren.wav` (from the extension bundle or App Group Library/Sounds) at ringer volume; time-sensitive breaks through Focus when allowed — needs iPhone audio — `ios/Shared/Notifier.swift`, `SirenAudio.swift` (`SirenSound`)
- [ ] Device: walking screen — siren loops (also with silent switch on), stops on incoming call (audio-session interruption; no CallKit), does not start during a call, on leaving the screen and on backgrounding/screen lock (P4/E1) — needs iPhone + real call — `ios/ShortsHunter/SirenAudio.swift`, `WalkView.swift`
- [ ] Device: pedometer background count — start walking screen, lock phone, walk 50 steps, unlock → counter caught up (re-query from walk start), no double count; at 0 the shield lifts and the grant starts — needs iPhone motion — `ios/ShortsHunter/PedometerSession.swift`, `AppModel.beginWalk`
- [ ] Device: emergency path — secondary button lifts the shield (`.defer`), logs the time (Settings history), next shield after 1 min of use for 30 min; 4th unlock in a day rejected — needs iPhone — `ShieldActionHandler`, `LockStateMachine.emergency`
- [ ] Device: DeviceActivityCenter.startMonitoring works from the ShieldAction and ActivityMonitor extensions (re-arming after emergency / day roll) — extension behavior undocumented, needs iPhone — `ios/Shared/LockEngine.swift`
- [ ] Device: bedtime — cross-midnight bedtime schedule (23:00-07:00) fires intervalDidStart/End; a threshold at bedtime posts only the sleep notification, no shield; after bedtime a used-up free time shows the shield silently — needs iPhone overnight — `ActivityScheduler.armBedtime`, `HunterActivityMonitor`
- [ ] Device: day roll at midnight removes shields and re-arms full free time (intervalDidStart of `daily`); app launch next day catches up if the extension did not run — needs iPhone overnight — `LockStateMachine.startDay`, `AppModel.onForeground`
- [ ] Device: 5 languages (switch via Settings → ShortsHunter → Language), Dark Mode readability, Dynamic Type on Home/Walk/Stats/Settings — needs iPhone — `ios/Resources/Localizable.xcstrings`, `ios/ShortsHunter/Theme.swift`
- [ ] Request the Family Controls (Distribution) entitlement for com.shortshunter.app, .ShieldConfiguration, .ShieldAction, .ActivityMonitor — Apple approval needed before TestFlight/App Store — https://developer.apple.com/contact/request/family-controls-distribution
- [ ] Re-render `ios/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png` from M12's final launcher vector once merged (current PNG drawn per 04 §7 by M15) — M12 vector not in this branch — `res/drawable/ic_launcher_foreground.xml` → 1024 px PNG
- [ ] Device: free-time change in Settings shows "Today: n min. The new value starts tomorrow.", today's threshold is not restarted, the new value is armed after midnight; steps / unlock minutes / bedtime changes apply at once without fresh minutes — needs iPhone overnight — `ios/ShortsHunter/SettingsView.swift`, `LockStateMachine.settings(for:)`, `.settingsChanged`
- [ ] Device: Motion & Fitness denied → Home and walking screen show the red "Steps can't be counted" card with Open Settings + emergency hint, no siren, shield stays — needs iPhone — `ios/ShortsHunter/Components.swift` (`MotionDeniedCard`)
<!-- append -->
# CLAUDE_CODE_TODO — sandbox-blocked handoff

Items the cloud sandbox could not do. Format: `- [ ] <what> — <why> — <path / command>`. Remove only when confirmed done.

## File deletions
<!-- append -->

## Build + test (local Gradle)
Local toolchain (2026-10-21): JDK 21 at `%USERPROFILE%\.jdks\jdk-21.0.12.1+1` (Gradle 8.11.1 cannot run on the system JDK 24/25), SDK at `%LOCALAPPDATA%\Android\Sdk`, `local.properties` created.
Run: `$env:JAVA_HOME="$env:USERPROFILE\.jdks\jdk-21.0.12.1+1"; .\gradlew.bat testDebugUnitTest assembleDebug lintDebug`
Confirmed 2026-10-21: build OK, 100/100 unit tests, 0 Kotlin warnings, lint 0 errors / 16 warnings (dependency-version notices + DataExtractionRules), no NewApi.
<!-- append -->

## Data / assets
- [ ] Confirm Shorts/Reels marker IDs from real dumps (M02 PROVISIONAL) — needs the user's phone — enable debug dump, `adb pull /sdcard/Android/data/com.shortshunter.app/files/dumps`
<!-- append -->

## Runtime checks (device, human-gated)
- [ ] Final-review minor: false ShortsGone from floating windows of other apps (Samsung Edge panel, chat heads) or if `DEFAULT_INPUT_METHOD` is unreadable — needs device; if seen, exempt by window type (`AccessibilityWindowInfo.TYPE_INPUT_METHOD` / non-application windows) — `detect/ShortsHunterService.kt`
- [ ] E6: deny ACTIVITY_RECOGNITION → Shorts gives warning then the gray "걸음 센서를 쓸 수 없어요" card, no siren; leaving Shorts re-arms — needs device
- [ ] Execute `docs/release/runtime_test_plan.md` on the user's phone — needs device
- [ ] M06 CallStateMonitor: real incoming/outgoing + VoIP call fires onChange(true/false) on API 31+ listener path (and <31 poll path if a device is available) — needs device + real call — `app/src/main/java/com/shortshunter/app/env/CallStateMonitor.kt`
- [ ] M06 ScreenStateMonitor: screen off/on broadcasts received while service running; no leaked receiver after stop() — needs device — `app/src/main/java/com/shortshunter/app/env/ScreenStateMonitor.kt`
- [ ] M06 StepSensor: step detector fires once per step on Samsung device; start() returns false with ACTIVITY_RECOGNITION denied — needs device sensor — `app/src/main/java/com/shortshunter/app/env/StepSensor.kt`
- [ ] M05 SirenPlayer: siren audible in silent/vibrate mode via STREAM_ALARM; alarm volume restored after stop() and after a forced start failure; double start/stop safe — needs device audio — `app/src/main/java/com/shortshunter/app/effects/SirenPlayer.kt`
- [ ] M05 OverlayPresenter: card drawn over YouTube Shorts/Instagram Reels; touches below the card reach the app (P4); Warning countdown ticks to 0, Siren flashes every 500 ms, update-in-place without flicker; no leaked window after hide() — needs device + accessibility service — `app/src/main/java/com/shortshunter/app/effects/OverlayPresenter.kt`
- [ ] M05 VibrationController: 250/150 ms pulses felt on API 31+ (VibratorManager + USAGE_ALARM on 33+) and, if available, an API 26-30 device — needs device vibrator — `app/src/main/java/com/shortshunter/app/effects/VibrationController.kt`
- [ ] M05 OverlayPresenter StepsUnavailableHint: gray card shown ~3 s then auto-hides; a Siren/Warning show() within 3 s is not hidden by the stale timer — needs device — `app/src/main/java/com/shortshunter/app/effects/OverlayPresenter.kt`
- [ ] M04 SettingsRepository: change a setting, kill app, relaunch → value persisted; fresh install → defaults — needs device/DataStore runtime — `app/src/main/java/com/shortshunter/app/settings/SettingsRepository.kt`
- [ ] M04 EmergencyLogRepository: record() → usedToday() increments immediately; survives process restart; resets after local midnight — needs device/DataStore runtime — `app/src/main/java/com/shortshunter/app/settings/EmergencyLogRepository.kt`
- [ ] M07 ShortsHunterService pipeline: open Shorts → warning → siren after delay; swipe to home/other app → ShortsGone (warning cancels; siren continues per D1); pull notification shade over Shorts → no ShortsGone; open keyboard (comment box) on Shorts → no ShortsGone; open ShortsHunter MainActivity → ShortsGone while overlay windows do not; per-app toggle off → no trigger; classification ≤1 per 300 ms during scroll — needs device + accessibility service — `app/src/main/java/com/shortshunter/app/detect/ShortsHunterService.kt`
- [ ] M07 ShortsHunterService teardown + exceptions: screen off / incoming call stop siren and restore alarm volume; call end while on Shorts re-triggers; disabling the service in Accessibility settings during a siren leaves no overlay, no sound, no sensor listener — needs device — same file
- [ ] M07 debug dump: debug build + debugDump on → files in `files/dumps` identical in format to old ScreenDumpService; release build never dumps (D7) — needs device — `app/src/main/java/com/shortshunter/app/detect/ScreenDumper.kt`
- [ ] M07 HandlerTimer + AccessibilityUiNode runtime behavior (warning delay fires once; classifier sees real node tree/bounds) — needs device — `app/src/main/java/com/shortshunter/app/alert/HandlerTimer.kt`, `app/src/main/java/com/shortshunter/app/detect/AccessibilityUiNode.kt`
- [ ] M09 onboarding/home runtime: fresh install → onboarding; step 2 "다음" disabled until service enabled, status flips 켜짐 on return (resumeTick); ACTIVITY_RECOGNITION dialog on API 29+, deny → warning + "앱 설정에서 허용하기"; battery settings screen opens on Samsung; 시작하기 → Home and survives relaunch; Home cards refresh on resume; 온보딩 다시 보기 → onboarding; Home ⇄ Settings incl. system back — needs device — `app/src/main/java/com/shortshunter/app/{MainActivity.kt,ui/onboarding/OnboardingScreen.kt,ui/home/HomeScreen.kt}`
- [ ] M13 StatsRepository persistence (after M16 wiring): watch Shorts ~1 min + leave during a warning, wait > 2 s, force-stop, relaunch → today's watch time / sessions / resisted unchanged and `firstEpochDay` unchanged; disable the accessibility service while watching → watch time up to that moment kept (tracker.flush + repo.flush); during a 100-step siren `files/datastore/stats.preferences_pb` is rewritten at most once per 2 s; device clock past local midnight → new day row — needs device + DataStore runtime — `app/src/main/java/com/shortshunter/app/stats/StatsRepository.kt`, `adb shell run-as com.shortshunter.app ls -l --time-style=full-iso files/datastore/`
- [ ] M12 overlay v2 look + P4: rounded 24 dp card, 12 dp side margins, status-bar inset + 8 dp from the top, 8 dp shadow; Warning amber countdown, Siren red/dark-red flash every 500 ms with progress bar per step, emergency outlined white pill (50 % alpha + "none left" at 0), Sleep indigo, StepsUnavailableHint gray + AllowanceInfo teal auto-hide after 3 s; taps in the side margins and on the status bar reach the app below; rotate portrait↔landscape and switch gesture/3-button navigation with the Sleep card or a siren up and no steps walked → card re-placed at once (12 dp side margins, status-bar inset + 8 dp, never wider than the display), no remove/add flicker — needs device + accessibility service — `app/src/main/java/com/shortshunter/app/effects/OverlayPresenter.kt`
- [ ] M12 theme + splash: window background and Android 12+ splash use the background token in light (#FBF8FF) and dark (#121318) with the adaptive icon; TimePickerDialog accent is brand indigo — needs device — `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`
- [ ] M12 launcher icon: crosshair + play on #3F51B5 renders in circle / rounded-square masks; Android 13+ themed icons use the monochrome layer; roundIcon on launchers that use it — needs device launcher — `app/src/main/res/mipmap-anydpi/ic_launcher.xml`
- [ ] M12 AlertPreview (after M17 wires it into Settings): siren + vibration audible ≤ 3 s at the chosen volume; STREAM_ALARM volume restored after auto-stop and after stop(); double play restarts — needs device audio — `app/src/main/java/com/shortshunter/app/effects/AlertPreview.kt`
- [ ] M14 SettingsRepository v2 upgrade: install the MVP build, change settings, install the v1 build over it → old values kept, `tiktok_enabled` reads on, `daily_allowance_min` reads 0; change both, kill app, relaunch → persisted — needs device/DataStore file — `app/src/main/java/com/shortshunter/app/settings/SettingsRepository.kt`
- [ ] M14 EmergencyLogRepository fail-closed: cold start straight into a siren → emergency button rejected only until `loaded` flips (normally well under 1 s), then accepted while under 3/day; count survives process restart — needs device/DataStore runtime — `app/src/main/java/com/shortshunter/app/settings/EmergencyLogRepository.kt`
- [ ] M14 TikTok whole app (D9; live from the M14 merge via the current service, toggle UI with M17): each installed TikTok-family app (`TargetApps.TIKTOK`) with the toggle on → any screen starts the flow; toggle off → nothing; leaving to the launcher → ShortsGone — needs device + TikTok apps — `app/src/main/java/com/shortshunter/app/detect/ShortFormRules.kt`
<!-- append -->
