# M15 — iOS app (Swift / SwiftUI, Screen Time API)

Waves 5-7 (parallel to Android). Goals: G4, G2, G3, G6. Decision: D11 (`00_PROJECT_OVERVIEW.md`).
Read `docs/04_DESIGN_SYSTEM.md` and `docs/05_LOCALIZATION.md`; read (never edit) the Android sources for copy and
behavior parity: `app/src/main/res/values*/strings_*.xml`, `alert/AlertStateMachine.kt`, `stats/` (if present).

## Owned files
`ios/**` only.

## Platform facts (why the iOS product is app-level)
- iOS has no API to read another app's screen, so "Shorts inside YouTube" cannot be detected. Screen Time API
  (FamilyControls + DeviceActivity + ManagedSettings, iOS 17.4+ (R1), `.individual` authorization) can: let the user pick
  apps (opaque tokens), get callbacks when their usage reaches a threshold, and shield (block) them with a custom card.
- Extensions cannot launch the host app; a shield button can only `.close` or `.defer`. Use a local notification
  ("Walk to unlock") that opens the app.
- Custom notification sounds play at ringer volume (critical alerts need an Apple entitlement — not requested).
- Building requires macOS + Xcode 16+, an Apple developer account and the Family Controls entitlement
  (development works with the capability; App Store distribution needs Apple's approval). None of this exists on
  the Windows dev machine → everything in Xcode is UNVERIFIED here and logged to `CLAUDE_CODE_TODO.md`.

## Product mapping (Android → iOS), same names and copy keys where possible
| Android | iOS |
|---|---|
| Shorts/Reels/TikTok detected | Selected apps (user picks YouTube, Instagram, TikTok… in `FamilyActivityPicker`) used today beyond **free time** |
| Free time 0-120 min (D8) | Same setting; 0 = shield immediately at monitoring start ("no free time") — threshold events need ≥ 1 min |
| Vibration + warning card, N s to leave | Time-sensitive notification "Caught you watching Shorts!" 1 min before the threshold (`eventWillReachThresholdWarning`) |
| Siren until N steps walked | Shield on the selected apps with the siren card copy + siren notification (custom sound from `app/src/main/res/raw/siren.wav`); in the app's walking screen the siren loops (`AVAudioSession .playback`) until steps are done or the screen is left |
| Walk N steps (D3: still watching → warning again) | Walking screen counts with `CMPedometer` from the unlock start (queried again on foreground, so backgrounded walking counts); at N → shield removed, a **grant** of `unlockGrantMin` (default 10, 5-60) more usage minutes, then shield again |
| Emergency unlock 3/day + 30 min strict | Shield secondary button "Emergency unlock (n left)" → ShieldAction removes the shield, logs the time, next threshold = 1 min for 30 min (strict) |
| Sleep window (no siren) | During bedtime the threshold only posts the sleep notification; no shield |
| E1/E2 screen off / calls stop alert (P4) | Siren audio stops on `AVAudioSession` interruption and on an active call (`CXCallObserver`); shields never cover Phone/emergency (system) |
| Stats + streak (D10) | Same counters in the App Group store: sessions (= thresholds reached), sirens (= shields), steps walked, emergency unlocks, resisted (= warning notification without reaching the threshold that day); streak = days without shield or emergency |

## Structure (XcodeGen; no checked-in .xcodeproj)
```
ios/
  project.yml                     # XcodeGen spec: 4 targets + core package, iOS 17.4 (R1), Swift 5.10, app group, entitlements
  README.md                       # how to build on a Mac (brew install xcodegen; xcodegen; open; signing; entitlements)
  ShortsHunterCore/               # SwiftPM package, Foundation-only (testable with `swift test` on macOS/Linux/Windows)
    Package.swift
    Sources/ShortsHunterCore/     # Settings (Codable), LockStateMachine (pure reducer), StatsMath, EmergencyLog, SleepWindow, SharedStore protocol
    Tests/ShortsHunterCoreTests/  # XCTest: state machine rows, stats, streak, emergency limit, sleep window, settings normalization
  ShortsHunter/                   # app target: SwiftUI App, Theme.swift (04 §2 tokens), Onboarding, Home, Walk, Stats, Settings, ScreenTimeController, PedometerSession, SirenAudio, Notifications
  ShieldConfiguration/            # ManagedSettingsUI ShieldConfigurationDataSource — siren card copy, colors from Theme tokens
  ShieldAction/                   # ShieldActionDelegate — primary: post "walk to unlock" notification + .close; secondary: emergency unlock
  ActivityMonitor/                # DeviceActivityMonitor — thresholds → shield / warning / sleep notification; grant & strict re-arm
  Resources/Localizable.xcstrings # en, ko, ja, zh-Hans, zh-Hant (all targets share keys; extension strings in their own catalogs if required)
  Resources/siren.wav             # copied from app/src/main/res/raw/siren.wav (≤ 30 s for notifications)
```
App Group `group.com.shortshunter.app`; bundle ids `com.shortshunter.app`, `.ShieldConfiguration`, `.ShieldAction`,
`.ActivityMonitor`. Entitlements: `com.apple.developer.family-controls`, app groups.

## Core (pure, `ShortsHunterCore`) — mirror the Android reducer style
```swift
public struct HunterSettings: Codable, Equatable { freeTimeMin 0...120 = 0, unlockSteps 10...1000 = 100,
  unlockGrantMin 5...60 = 10, sleepEnabled = true, sleepStartMinute = 1380, sleepEndMinute = 420, onboardingDone = false
  func normalized() -> Self }
public enum LockState: Codable, Equatable { case monitoring, warned, shielded(stepsRemaining: Int), granted(untilUsageMin: Int), sleepNotified }
public enum LockEvent { case thresholdWarning, thresholdReached, stepsWalked(Int), emergencyUnlock, grantUsed, dayRolled, sleepStarted, sleepEnded }
public enum LockEffect: Equatable { case applyShield, removeShield, startMonitoring(thresholdMin: Int), notify(NotificationKind), playSiren, stopSiren, recordEmergency(Date), stats(StatsDelta) }
public enum LockStateMachine { public static func reduce(_ s: LockSnapshot, _ e: LockEvent, env: LockEnv, cfg: HunterSettings) -> (LockSnapshot, [LockEffect]) }
```
Rules: strict window (30 min after emergency) → next threshold 1 min, free time ignored; emergency limit 3/day
(fail-closed if the log can't be read); bedtime → `notify(.sleep)` only; `dayRolled` → monitoring with the full free time.

## Screens (same order and copy keys as Android, 04 §8.7)
Onboarding: intro → Screen Time permission (disclosure: uses Apple Screen Time; the app only gets opaque app tokens,
never content; nothing leaves the device; no network) → Motion & Fitness permission → notifications → pick apps →
done. Home: hero status (monitoring on/off), today card, streak, "Walk to unlock" button when shielded. Walk screen:
big remaining-steps counter + progress, siren playing, emergency hint. Stats: 7-day bars + totals + best streak.
Settings: apps, free time, steps to unlock, grant minutes, bedtime, emergency log, language (opens iOS Settings),
about. All strings via the String Catalog in 5 languages (05).

## Lead decisions (2026-10-21, after attempt 1)
- Q1 Free time 0: a siren is counted when usage raises the shield or when the user walks off a start-of-day shield — accepted.
- Q2 Extra `resync` reducer event (re-apply state after app selection / settings change) — accepted, part of the API.
- Q3 Screen Time cannot report partial usage, so changing **free time** mid-period would hand out fresh minutes.
  iOS applies free-time changes from the next day roll; the settings caption says so (platform difference, D11).
  Steps / grant / bedtime changes apply immediately.
- Q4 Motion & Fitness denied: the shield stays (no bypass on iOS); Home and Walk show why and how to fix it (open
  Settings) and point to emergency unlock. Documented as a platform difference from Android E6.
- Q5 CallKit is removed (China App Store risk); `AVAudioSession` interruption alone stops the siren on calls (P4).
- Q6 iOS-only keys are aligned with Android keys by M17/M18 (M18 owns the final ja/zh wording on both platforms).
- Q7 AppIcon is re-rendered from the M12 vector (`app/src/main/res/drawable/ic_launcher_*.xml`) after M12 merges.

## Lead decisions (after review attempt 1)
- R1 Deployment target **iOS 17.4** (was 16.0): `DeviceActivityEvent(..., includesPastActivity: false)` makes re-armed
  thresholds (grant, strict, resync) count from the restart; iOS 17.4 (R1)-17.3 counted from 00:00 and broke the walk →
  grant loop. Remove the pre-17.4 code paths. (iOS 17.4+ is the overwhelming majority in 2026.)
- R2 iOS Home "Today" has no Resisted tile (iOS only knows it at day end); Resisted stays in the 7-day Stats totals.
  Documented platform difference.
- R3 A free-time change applies immediately while the state is a standing shield with today's usage 0 (no minutes can
  leak); otherwise from the next day roll (Q3).

## Acceptance criteria
- AC1 `ios/project.yml` defines the 4 targets + package dependency, deployment iOS 17.4 (R1), app group + Family Controls
  entitlements files, Info.plist keys (`NSMotionUsageDescription`, localized). README lists exact Mac build steps.
- AC2 `ShortsHunterCore` has no import other than Foundation and ≥ 25 XCTest cases covering every reducer row,
  strict, emergency limit, bedtime, day roll, stats, streak. (Run with `swift test` if a Swift toolchain is available;
  otherwise mark UNVERIFIED and log.)
- AC3 Every Android feature row in the mapping table has iOS code (Reviewer traces each row).
- AC4 P1: no `URLSession`, no network, no analytics, no third-party packages. P2: no content reading. P4: siren audio
  stops on interruption/call.
- AC5 Localizable.xcstrings: every key in en, ko, ja, zh-Hans, zh-Hant (`state: translated`), glossary terms (05 §5),
  copy matches the Android strings for shared concepts.
- AC6 Theme.swift = 04 §2 hex values; shield uses alert palette; SF Symbols only.
- AC7 `CLAUDE_CODE_TODO.md` gets an "iOS (Mac required)" section: xcodegen generate, build each target, run tests,
  device checks (authorization, threshold callbacks, shield, notification sound, pedometer background count,
  emergency path, bedtime), Family Controls distribution entitlement request.

## Out of scope
Android files, widgets, Apple Watch, DeviceActivityReport extension (watch-time charts on iOS — deferred; stats use
the app's own counters).
