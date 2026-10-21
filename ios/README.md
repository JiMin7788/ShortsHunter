# ShortsHunter for iOS

iOS version of ShortsHunter (decision D11): iOS can't read other apps' screens, so it works at app level with
Apple's Screen Time API. The user picks apps (YouTube, Instagram, TikTok…) in `FamilyActivityPicker`; after the
daily **free time** a time-sensitive warning arrives 1 minute early, then the apps are **shielded** with the
siren card and a siren notification. Walking **N steps** on the walking screen (siren loops there) lifts the
shield for **unlockGrantMin** minutes, then it comes back. 3 emergency unlocks a day (30-minute strict window
after each), bedtime = notification only, on-device stats and streaks. No network, no analytics, no
third-party packages.

## Layout

| Path | What |
|---|---|
| `project.yml` | XcodeGen spec: app + 3 extensions + local package, iOS 17.4, entitlements, Info.plist keys |
| `ShortsHunterCore/` | Foundation-only Swift package: `HunterSettings`, `LockStateMachine` (pure reducer), `StatsMath`, `EmergencyLog`, `SleepWindow`/`LocalDay`, `SharedStore` + XCTest |
| `ShortsHunter/` | SwiftUI app: `Theme.swift` (04 §2 tokens), components, Onboarding, Home, Walk, Stats, Settings, `ScreenTimeController`, `PedometerSession`, `SirenAudio` |
| `Shared/` | Compiled into the app, ShieldAction and ActivityMonitor: `LockEngine` (load → reduce → save → effects), Screen Time adapters (shield, DeviceActivity schedules), `Notifier` |
| `ShieldConfiguration/` | `ShieldConfigurationDataSource`: siren card (alert palette, SF Symbol) |
| `ShieldAction/` | `ShieldActionDelegate`: primary "Walk to unlock" → notification + close; secondary → emergency unlock |
| `ActivityMonitor/` | `DeviceActivityMonitor`: day roll, bedtime, 1-minute warning, thresholds |
| `Resources/` | `Localizable.xcstrings` + `InfoPlist.xcstrings` (en, ko, ja, zh-Hans, zh-Hant), `siren.wav` (notification sound: whoop + loop ×3, 7 s), `siren_loop.wav` (walking-screen loop, 2 s), `unlock_fanfare.wav` (once when the walk completes) — sound v1, `docs/06_SOUND.md`, `Assets.xcassets` (AppIcon), `PrivacyInfo.xcprivacy` |
| `SupportingFiles/` | Entitlements (Family Controls, App Group `group.com.shortshunter.app`, time-sensitive notifications); XcodeGen writes the Info.plists here |

## Build on a Mac

Requirements: macOS 14.5+, Xcode 16+, an Apple developer account, a physical iPhone on iOS 17.4+ (Screen Time
APIs do not work in the Simulator).

1. Install XcodeGen: `brew install xcodegen`
2. Generate the project: `cd ios && xcodegen generate`
3. Open it: `open ShortsHunter.xcodeproj`
4. Signing: for **each** of the 4 targets (ShortsHunter, ShieldConfigurationExtension, ShieldActionExtension,
   ActivityMonitorExtension) pick your Team under *Signing & Capabilities* (automatic signing). Xcode registers the
   bundle ids `com.shortshunter.app`, `.ShieldConfiguration`, `.ShieldAction`, `.ActivityMonitor` and the App
   Group `group.com.shortshunter.app`. The entitlements files already request Family Controls, the App Group
   and (app, ShieldAction, ActivityMonitor) Time Sensitive Notifications. If the bundle ids are taken, change
   the prefix in `project.yml` **and** the App Group id in `SupportingFiles/*.entitlements` and
   `ShortsHunterCore/Sources/ShortsHunterCore/SharedStore.swift` (`appGroup`).
5. Localizations: *Project → Info → Localizations* should list English, Korean, Japanese, Chinese (Simplified)
   and Chinese (Traditional). If XcodeGen only added English, add the other four with **+** (choose the existing
   String Catalogs; their strings are already translated).
6. Run the `ShortsHunter` scheme on the device. Command line build without signing:
   `xcodebuild -project ShortsHunter.xcodeproj -scheme ShortsHunter -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build`
7. Core tests: `cd ShortsHunterCore && swift test` (macOS, Linux or Windows with a Swift toolchain).

### Family Controls entitlement

Development builds work with the Family Controls capability on your own devices. App Store / TestFlight
distribution needs Apple's approval of the *Family Controls (Distribution)* entitlement for **each** of the four
bundle ids: request it at <https://developer.apple.com/contact/request/family-controls-distribution> (App Store
Connect account holder), then regenerate the provisioning profiles.

## Notes

- Custom notification sounds play at ringer volume (no critical-alert entitlement). The siren in the walking
  screen uses `AVAudioSession .playback`, so it sounds with the silent switch on; it stops on any audio
  interruption (incoming call, Siri, alarm) and when the screen is left or the app goes to the background.
  CallKit is not linked (China App Store; the interruption already covers calls).
- Free-time changes apply from the next day roll (Screen Time can't report partial usage); steps, unlock minutes
  and bedtime apply immediately without restarting a running threshold (`LockEvent.settingsChanged`).
- Free-time changes also apply at once while the apps sit behind the standing shield and haven't been unlocked
  today (no usage, nothing can leak — Lead decision R3).
- Motion & Fitness denied: the shield stays (only an emergency unlock lifts it, or a new day if there is free
  time); Home and the walking screen explain why and open Settings.
- Notifications off (denied, or skipped in setup): Home shows a "Notifications are off" card (Allow / Open
  Settings). The app saves the permission to the App Group on every foreground; while it is off, the shield card
  says "Open ShortsHunter to walk off the shield" and its primary button reads "Close" (it can't open the app).
- Home "Today" has no Resisted tile: iOS only learns "resisted" at day end; it is in the 7-day Stats totals (R2),
  labelled "Days resisted" with a caption (at most one per day).
- The walking screen's "n of N steps" uses the steps the shield started with (`LockSnapshot.shieldSteps`), so a
  "Steps to unlock" change during a shield doesn't distort it.
- Shields never cover Phone or emergency calls (system apps can't be shielded).
- Deployment target iOS 17.4 (Lead decision R1): every threshold uses `includesPastActivity: false`, so a
  re-armed grant / strict / resync threshold counts only usage after it was armed (earlier iOS versions counted
  from 00:00, which broke the walk → grant loop).
- String keys are maintained by hand in the catalogs (`extractionState: manual`, `SWIFT_EMIT_LOC_STRINGS = NO`).
  Add every new key in all 5 languages.
