# M15 Agent Report — attempt 1 (incl. 1b: Lead decisions)

Branch: `wave5/M15` · Goals served: G4, G2, G3, G6 · Decision: D11

## Files changed
- `ios/project.yml` — XcodeGen spec: app `ShortsHunter` + `ShieldConfigurationExtension`, `ShieldActionExtension`, `ActivityMonitorExtension` (app-extension), local package `ShortsHunterCore`, iOS 16.0, Swift 5 mode, entitlements, Info.plist keys (incl. `NSMotionUsageDescription`, `NSExtension` points), shared scheme
- `ios/README.md` — exact Mac build steps, signing, localizations, Family Controls distribution request, platform notes
- `ios/.gitignore` — generated `.xcodeproj`, XcodeGen Info.plists, SwiftPM build dirs
- `ios/ShortsHunterCore/Package.swift` — Foundation-only package (tools 5.10, iOS 16 / macOS 13)
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/HunterSettings.swift` — settings (spec fields/ranges/defaults), `normalized()`, tolerant decoding; 1b: `pendingFreeTimeMin`, `requestFreeTime`, `rolledOver`, `nextFreeTimeMin`
- `.../LockStateMachine.swift` — `LockState`, `LockEvent` (+ `resync`, 1b: `settingsChanged`, both documented), `LockEffect`, `NotificationKind`, `LockSnapshot`, `LockEnv` (+ `make`), pure `LockStateMachine.reduce`; 1b: `settings(for:env:cfg:)` (pending free time applied on a new day)
- `.../StatsMath.swift` — `StatsDelta`, `DayStats`, `StatsHistory`, merge/90-day prune, current/best streak, 7-day series, totals
- `.../EmergencyLog.swift` — 3/day limit, count per local day, fail-closed `left`, 30-day prune, strict JSON codec
- `.../SleepWindow.swift` — bedtime window (Android parity) + `LocalDay` day indexes (Gregorian, zone-aware)
- `.../SharedStore.swift` — `SharedStore` protocol, `WalkProgress`, `UserDefaultsSharedStore` (App Group)
- `ios/ShortsHunterCore/Tests/ShortsHunterCoreTests/{LockStateMachineTests,CoreHelpersTests,TestSupport}.swift` — 68 XCTest cases + fakes
- `ios/Shared/LockEngine.swift` — load → (roll pending settings) → reduce → save → effects (app, ShieldAction, ActivityMonitor)
- `ios/Shared/ScreenTimeAdapters.swift` — activity/event/store names, `SelectionCodec`, `ShieldController` (ManagedSettings), `ActivityScheduler` (DeviceActivity daily + bedtime)
- `ios/Shared/Notifier.swift` — local notifications (time-sensitive, siren sound), local `Logger`
- `ios/ShieldConfiguration/ShieldConfigurationProvider.swift` — siren card (alert palette, SF Symbol, shared copy keys)
- `ios/ShieldAction/ShieldActionHandler.swift` — primary: walk notification + `.close`; secondary: emergency unlock (`.defer` / `.none`)
- `ios/ActivityMonitor/HunterActivityMonitor.swift` — `DeviceActivityMonitor` callbacks → `LockEvent`
- `ios/ShortsHunter/ShortsHunterApp.swift` — `@main`, `RootView` (onboarding / NavigationStack), `NotificationRouter`
- `ios/ShortsHunter/AppModel.swift` — app state, permissions, settings/selection writes, walking session; 1b: `requestFreeTime`, `settingsChanged` for other settings, `motionUnavailable`
- `ios/ShortsHunter/Theme.swift` — 04 §2 color tokens (light/dark), alert palette, spacing, radii, type roles
- `ios/ShortsHunter/Components.swift` — `ShortsHunterTheme`, `Card`, `SectionHeader`, `HeroStatusCard`, `StatTile`, `Caption`, `SwitchRow`, `IntSliderRow`, `TimeRow`, `NavRow`, `WeeklyBarChart`; 1b: `MotionDeniedCard`
- `ios/ShortsHunter/{OnboardingView,HomeView,WalkView,StatsView,SettingsView}.swift` — screens
- `ios/ShortsHunter/{ScreenTimeController,PedometerSession,SirenAudio}.swift` — FamilyControls auth, CMPedometer, siren loop + P4 (1b: no CallKit) + notification-sound install
- `ios/Resources/Localizable.xcstrings` — 114 keys × en, ko, ja, zh-Hans, zh-Hant (all `translated`)
- `ios/Resources/InfoPlist.xcstrings` — `NSMotionUsageDescription`, `CFBundleDisplayName` × 5 locales
- `ios/Resources/siren.wav` — byte-identical copy of `app/src/main/res/raw/siren.wav` (2.0 s, 16-bit mono PCM)
- `ios/Resources/Assets.xcassets/**` — AppIcon (1024 px PNG drawn per 04 §7)
- `ios/Resources/PrivacyInfo.xcprivacy` — no tracking, no collected data, UserDefaults reason `1C8F.1` (App Group)
- `ios/SupportingFiles/*.entitlements` — Family Controls + App Group (all 4); time-sensitive notifications (app, ShieldAction, ActivityMonitor)
- `CLAUDE_CODE_TODO.md` — section "iOS (Mac required)" (22 items)
- `docs/reports/M15_report.md` — this report

## Lead decisions (attempt 1b, `docs/modules/M15_IOS.md`)
| Q | Decision | Implementation / evidence |
|---|---|---|
| Q1 | Siren counted when usage raises the shield or a start-of-day shield is walked off | Unchanged: `LockStateMachine.reached` / `walked` (`shieldCounted`); tests `testThresholdReachedShieldsAndSirens`, `testStandingShieldWalkedOffCountsSiren` |
| Q2 | `resync` is part of the API | Doc comment on `LockEvent.resync` (same day vs new day semantics); tests `testResync*` (5) + `testFirstResyncStartsTheDay` |
| Q3 | Free-time changes apply from the next day roll; caption in Settings; steps / grant / bedtime immediately | `HunterSettings.pendingFreeTimeMin` + `requestFreeTime` / `rolledOver`; `LockStateMachine.settings(for:env:cfg:)` applies the pending value when an event starts a new day (the reducer uses it, `LockEngine` persists it). Other settings send the new `LockEvent.settingsChanged`, which never restarts a running threshold (shield steps clamped, new grant from the next walk, bedtime applied now). Settings slider shows the value from tomorrow on + captions `settings_free_time_pending %lld`, `settings_free_time_next_day` (5 languages). Tests: `testFreeTimeRequestWaitsForDayRoll`, `testPendingFreeTimeSurvivesEncoding`, `testDayRollAppliesPendingFreeTime`, `testSettingsForEventRollsPendingOnlyOnNewDay`, `testResyncSameDayIgnoresPendingFreeTime`, `testSettingsChanged*` (5) |
| Q4 | Motion & Fitness denied keeps the shield; Home and Walk show why + Open Settings + emergency hint | `AppModel.motionUnavailable`; `MotionDeniedCard` (`errorContainer`, `motion_denied_title` / `motion_denied_body`, `onb_open_settings`, `walk_emergency_hint %lld` / `overlay_emergency_none`) on Home (when monitoring) and Walk; no siren in that case; reducer unchanged (no unlock) |
| Q5 | Remove CallKit | `CXCallObserver` and `import CallKit` removed from `SirenAudio`; doc comment explains why (China App Store) and that any `AVAudioSession` interruption stops the siren and a call blocks activation of the non-mixable session |
| Q6 | No action now | — |
| Q7 | AppIcon re-render after M12 | TODO kept: re-render `ios/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png` from `app/src/main/res/drawable/ic_launcher_*.xml` once M12 merges (`CLAUDE_CODE_TODO.md`, last iOS item) |

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| AC1 project.yml | 4 targets + `packages: ShortsHunterCore` dependency in each; `deploymentTarget iOS 16.0`; `CODE_SIGN_ENTITLEMENTS` → `SupportingFiles/*.entitlements` (family-controls + `group.com.shortshunter.app`); `NSMotionUsageDescription` in Info.plist properties, localized in `InfoPlist.xcstrings`; README "Build on a Mac" steps 1-7. Parsed with PyYAML + structural check (targets, bundle ids, extension points, principal classes exist in sources, every source path exists, entitlements plist content) → `OK` | PASS (generation/build runtime-only: no Mac) |
| AC2 core Foundation-only, ≥ 25 tests | Only `import Foundation` in `Sources/` (grep). 68 XCTest cases: every reducer row (`LockStateMachineTests`, 43: dayRolled ×7, warning ×3, threshold/grant ×5, steps ×4, emergency/strict ×8, bedtime ×3, resync ×6, free-time change/settingsChanged ×7), strict (`testStrictWindowMakesGrantOneMinute`, `testStrictWindowIgnoresFreeTimeAcrossMidnight`, `testStrictExpiresAfterThirtyMinutes`), emergency limit (`testEmergencyRejectedAtDailyLimit`, `testEmergencyFailsClosedWhenLogUnreadable`, `testEmergencyLimitResetsOnNewDay`), bedtime (`testThresholdReachedAtBedtimeOnlyNotifiesSleep`, `testSleepStarted…`, `testSleepEnded…`), day roll (`testDayRolled*`, `testEventOnNewDayRollsFirstThenApplies`), stats (`StatsMathTests` ×6), streak (`testStreakCountsSirenFreeDaysSinceTracking`, `testSirenOrEmergencyBreaksStreakAndKeepsBest`), settings normalization (`SettingsTests` ×6). **Run:** Swift 6.4.1 (Linux, WSL) `swift test` → `Executed 68 tests, with 0 failures (0 unexpected)`; `swift build --build-tests` → 0 warnings | PASS (verified) |
| AC3 every mapping row has iOS code | See "Android → iOS mapping" below (file + symbol per row) | PASS (runtime-only behavior logged) |
| AC4 P1/P2/P4 | Grep over all `ios/**/*.swift`: no `URLSession`, `URLRequest`, `NWConnection`, `Network`, analytics, `WKWebView`, `performAction`; no third-party packages (only the local core package); no CallKit. P2: only opaque `FamilyActivitySelection` tokens stored (`SelectionCodec`); app labels in Settings are system-rendered `Label(token)`; no content APIs exist/are used. P4: `SirenAudio` stops on every `AVAudioSession.interruptionNotification` (incoming call, Siri, alarm) and can't activate during a call; `WalkView` stops it on leaving / backgrounding (E1) | PASS (audio behavior runtime-only) |
| AC5 String Catalog | Script: 114 catalog keys = 114 keys used in code (none missing, none unused); every key has en, ko, ja, zh-Hans, zh-Hant with `state: translated`; placeholder types match the key per locale (incl. plural variants); glossary spot checks (05 §5: Shorts, siren, steps to unlock, emergency unlock, Sleep mode/bedtime, free time, resisted, streak, Stats, Settings, setup, Screen Time, TikTok（抖音）) → `OK`. 29 keys share Android names; their en/ko values are identical to `values/` / `values-ko/` | PASS |
| AC6 Theme / shield / symbols | `Theme.swift` hex values = 04 §2 table (light/dark brand scheme + alert palette); grep: no color literal outside `Theme.swift`; shield: `backgroundColor: Theme.Alert.siren`, white text, white primary button with `alertSiren` label; icons are SF Symbols only (`figure.walk`, `checkmark.shield.fill`, …) | PASS |
| AC7 TODO "iOS (Mac required)" | `CLAUDE_CODE_TODO.md` §"iOS (Mac required)": xcodegen generate, build each target, run tests, signing, device checks (authorization, picker, threshold callbacks + warning, threshold semantics per iOS version, shield card, shield buttons, notification sound, siren P4, pedometer background count, emergency path, extension `startMonitoring`, bedtime, day roll, free-time-next-day, motion denied, languages/dark mode), Family Controls distribution request, icon re-render | PASS |

## Android → iOS mapping (AC3)
| Android | iOS implementation |
|---|---|
| Shorts/Reels/TikTok detected | Apps picked in `FamilyActivityPicker` (`OnboardingView` step 5, `SettingsView`), stored as tokens (`Shared/ScreenTimeAdapters.swift` `SelectionCodec`); usage threshold event on them (`ActivityScheduler.startDaily`), callback `HunterActivityMonitor.eventDidReachThreshold` → `LockEvent.thresholdReached` |
| Free time 0-120 min (D8), 0 = shield at start | `HunterSettings.freeTimeMin` (0...120, default 0) + slider in `SettingsView` (changes apply from the next day, Q3); `LockStateMachine.armLimit`: no free time left outside bedtime → standing shield (`applyShield`, schedule-only monitoring), else threshold of the remaining minutes (≥ 1) |
| Vibration + warning card, N s to leave | `DeviceActivitySchedule.warningTime` = 1 min (thresholds ≥ 2 min) → `eventWillReachThresholdWarning` → `LockEvent.thresholdWarning` → `notify(.warning)`: time-sensitive "Caught you watching Shorts!" (`Notifier`) |
| Siren until N steps walked | `reached()` → `applyShield` (`ShieldController.apply`, ManagedSettings) + siren card (`ShieldConfigurationProvider`, `overlay_siren_title` / `overlay_siren_steps`) + `notify(.siren)` with `siren.wav`; walking screen loops the siren (`SirenAudio`, `.playback`) until steps are done or the screen is left (`WalkView`, `AppModel.beginWalk/endWalk`) |
| Walk N steps; D3 still watching → warning again | `PedometerSession.startUpdates(from: walk start)`, restarted on foreground; `WalkProgress.consume` sends only new steps → `LockEvent.stepsWalked`; at 0: `removeShield` + grant threshold of `unlockGrantMin` (5-60, default 10) on event `grant` → warning 1 min before its end → `grantUsed` → shield again |
| E6 steps unavailable | Platform difference (Q4): the shield stays; `MotionDeniedCard` on Home and Walk (reason, Open Settings, emergency hint); no siren on the walking screen |
| Emergency unlock 3/day + 30 min strict | Shield secondary button "Emergency unlock (n left)" (`ShieldConfigurationProvider`, hidden at 0) → `ShieldActionHandler` → `LockEvent.emergencyUnlock` → `removeShield`, `recordEmergency` (App Group log, Settings history), `strictUntil = now + 30 min`, next threshold 1 min (`strictThresholdMin`); fail-closed when the log is unreadable (`EmergencyLog.left(nil) == 0`) |
| Sleep window (no siren) | `LockEnv.inSleepWindow`; at bedtime thresholds → `notify(.sleep)` only (`sleepNotified`), warnings suppressed; bedtime activity (`ActivityScheduler.armBedtime`) → `sleepStarted` (lifts a standing shield) / `sleepEnded` (used-up free time → silent standing shield) |
| E1/E2 screen off / calls stop alert (P4) | `SirenAudio`: any `AVAudioSession` interruption stops the siren (calls, Siri, alarms), no activation during a call; `WalkView` stops on `scenePhase != .active` (lock/background); system never shields Phone/emergency |
| Stats + streak (D10) | `StatsDelta` effects from the reducer (sessions, sirens, steps walked, emergency unlocks, resisted at day roll) → `SharedStore.applyStats` → `StatsHistory` (90 days, App Group); streak/best streak `StatsMath`; UI `StatsView` (7-day bars + totals + streaks), Home today card + streak tile |

## Verify
- Android Gradle build: not applicable — `ios/**` is outside the Gradle project; M15 changed no Android file (only `ios/`, `CLAUDE_CODE_TODO.md`, this report).
- Core: `MSYS_NO_PATHCONV=1 wsl -d Ubuntu -u root -- bash -lc 'cp -r …/ios/ShortsHunterCore /tmp/shcore && cd /tmp/shcore && /opt/swift/usr/bin/swift test'` (Swift 6.4.1-RELEASE, x86_64-unknown-linux-gnu, swift-corelibs-foundation):
  - `Executed 68 tests, with 0 failures (0 unexpected)`
  - `swift build --build-tests`: 0 warnings, 0 errors
- String Catalogs: valid JSON (Python `json`), 114 + 2 keys, key/placeholder/locale/glossary script → `OK: no issues`.
- `project.yml`: parsed with PyYAML 6.0.3 (installed to the scratchpad only) + structural check → `OK: project.yml structure valid`; entitlements and privacy manifest parsed with `plistlib`.
- iOS-framework code (SwiftUI, FamilyControls, ManagedSettings(UI), DeviceActivity, CoreMotion, AVFoundation, UserNotifications): **UNVERIFIED** — no Xcode/iOS SDK on Windows; written against iOS 16 / Xcode 16 APIs and reviewed by hand (logged in TODO).

## Design system checklist (04 §8, items that apply)
- §8.1 no color literal outside `Theme.swift` (grep in the check script).
- §8.3 every visible string comes from the catalog in 5 locales; only numbers use `Text(verbatim:)` (bar values, `n / 6` step progress = Android `translatable="false"`, version).
- §8.4 one control per `HunterSettings` field in Settings: free time (pending value shown, with captions), steps to unlock, grant minutes, Sleep mode switch + start/end; `onboardingDone` = onboarding / "Run setup again"; `pendingFreeTimeMin` is the free-time control's own state.
- §8.7 same copy keys where the concept is shared (29 keys), same tokens, same screen order (Home → Stats → Settings; onboarding intro → permission(s) → … → done).
- §8.8 dark mode: only onX-on-X pairs (hero `onPrimaryContainer`/`primaryContainer`, `onErrorContainer`/`errorContainer` incl. `MotionDeniedCard`; text `onSurface`/`onSurfaceVariant` on `background`/`surfaceContainer`); shield text white on `alertSiren`.
- §1.2 alert colors only on the shield; §1.3 resisted / streak numbers in `secondary`, sirens / emergency neutral; §1.1 the emergency button is hidden (not dead) when none are left; SF Symbols only; emoji only in the siren title and the streak value (🔥).

## Localization checklist (05 §2-§3)
- keys: 114 in `Localizable.xcstrings`, 2 in `InfoPlist.xcstrings`, each in en, ko, ja, zh-Hans, zh-Hant (`translated`, `extractionState: manual`). 1b: added `motion_denied_title`, `motion_denied_body`, `settings_free_time_next_day`, `settings_free_time_pending %lld`; removed `walk_unavailable`.
- plurals: English `one`/`other` for `stats_streak_days %lld`, `stats_days %lld`, `home_hero_on_body %lld`; CJK single form; other counts use invariant wording ("min", "left", "Steps left: n").
- placeholders: interpolation keys (`key %lld`, `key %@`), positional `%1$lld`/`%2$lld` where the order changes (ja); parity checked per locale.
- dates: `Date.formatted(date: .abbreviated, time: .shortened)` (emergency log), `.dateTime.weekday(.narrow)` (chart), locale-aware; voice: ko 해요체, ja です/ます, zh 你.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Everything outside `ShortsHunterCore`: Xcode project generation, compiling the 4 targets, signing, and all device behavior (authorization, picker, threshold/warning callbacks, shield card and buttons, notification sound, siren P4, pedometer background count, emergency path, bedtime and day-roll callbacks, free-time change next day, motion-denied card, localization at runtime, dark mode).
- `DeviceActivityEvent` threshold semantics on iOS 16-17.3 vs 17.4+ (`includesPastActivity: false`) and `startMonitoring` from the ShieldAction / ActivityMonitor extensions.
- AppIcon to be re-rendered from M12's launcher vector after M12 merges (Q7).

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
| ID | Check | Expected |
|---|---|---|
| iOS-1 | Fresh install → onboarding; deny then approve Screen Time | Next disabled until approved; status "Allowed" |
| iOS-2 | Free time 2 min, use a picked app | Warning notification ~1 min before; at 2 min siren notification + red siren card |
| iOS-3 | Free time 0 after setup | Picked apps shielded immediately, no notification |
| iOS-4 | Shield → "Walk to unlock" | App closes, notification; tap → walking screen, siren loops (also on silent) |
| iOS-5 | Walk with screen locked, then unlock | Counter catches up, no double count; at 0 shield lifts, Home "Unlocked for 10 min" |
| iOS-6 | Use the app through the grant | Warning 1 min before end, then shield again |
| iOS-7 | Incoming call / leave walking screen / lock | Siren stops immediately (P4/E1); shield stays |
| iOS-8 | Emergency unlock ×4 in one day | 1-3 lift the shield and appear in Settings history; button hidden after 3; shield again after 1 min of use within 30 min |
| iOS-9 | Bedtime 23:00-07:00, reach free time at 23:30 | Only "It's bedtime" notification, no shield; next morning silent shield if free time was used after midnight |
| iOS-10 | Midnight | Shields drop, full free time re-armed (a pending free-time change applied); stats move to a new day; streak counts siren-free days |
| iOS-11 | Change free time mid-day; change steps / unlock minutes / bedtime | Caption "Today: n min. The new value starts tomorrow."; today's limit unchanged; other changes apply at once without extra minutes |
| iOS-12 | Deny Motion & Fitness, get shielded | Red "Steps can't be counted" card on Home and Walk with Open Settings + emergency hint; no siren; shield stays |
| iOS-13 | Switch language (Settings → ShortsHunter → Language) ko/ja/zh-Hans/zh-Hant, dark mode | All screens, shield and notifications translated; readable in dark mode |

## Open questions / assumptions
1. Resolved by the Lead (Q1-Q7, table above).
2. `settingsChanged` (new in 1b) is how Q3's "steps / grant / bedtime apply immediately" is implemented without handing out fresh minutes: a running grant keeps its length, the new grant applies from the next walk; raising steps never lengthens a running shield (lowering clamps it).
3. Remaining small leak: an app-selection change (`resync`) must restart the running threshold with the new tokens, so minutes used inside that segment are not deducted.
4. Shield cards are static: no 500 ms flash (`alertSirenFlash` unused on iOS) and the steps line may be cached by the system until the shield is shown again.
5. Added beyond the spec structure, required for a working build/distribution: `ios/Shared/`, `SupportingFiles/` (entitlements), time-sensitive-notifications entitlement (required for `.timeSensitive`), `PrivacyInfo.xcprivacy`, AppIcon. Extension targets are named `*Extension` so their modules don't collide with the ManagedSettings types `ShieldConfiguration` / `ShieldAction`.

## blocked_by
- none

## contract_change_request
- none
