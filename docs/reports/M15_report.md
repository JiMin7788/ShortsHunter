# M15 Agent Report — attempt 2 (+ review attempt 2 minors)

Branch: `wave5/M15` · Goals served: G4, G2, G3, G6 · Decisions: D11, Q1-Q7, R1-R3

## Review attempt 2 minors (verdict PASS, fixed before merge)
| # | Issue | Fix | Evidence |
|---|---|---|---|
| 1 | Prominent buttons: white label on dark-mode `primary` (#BAC3FF) ≈ 1.7:1 | `PrimaryButtonStyle` in `Components.swift` (`Theme.primary` background, `Theme.onPrimary` label, ≥ 48 pt, 50 % when disabled) replaces all 8 `.borderedProminent` buttons (Home, Onboarding ×6, `MotionDeniedCard`) | grep: no `borderedProminent` left |
| 2 | resync in `.warned` lost the used minutes | Books `usageMin += armedThresholdMin - 1` with the 1-minute re-arm, so usage + armed still ends at the original threshold | `testResyncAfterWarningBooksUsedMinutes`; grant case asserts usage 39 in `testResyncAfterGrantWarningReArmsOneGrantMinute` |
| 3 | Sleep mode turned off at night (free time 0, bedtime 1-minute threshold) changed nothing | `settingsChanged` gets the sleepEnded row: `.monitoring` with no free time left, not strict, outside bedtime → `armLimit` (standing shield); `testSettingsChangedNeverRestartsRunningThreshold` now uses realistic running states (free time left / running grant) | `testSleepModeTurnedOffAtBedtimeShieldsWithoutFreeTime` |
| 4 | `beginWalk` could start the siren for a shield lifted meanwhile | `beginWalk` calls `reload()` before its guard | `AppModel.swift` |
| 5 | Copy | `settings_free_time_next_day` now names the R3 case exactly ("locked since the day started and you haven't used them yet"); `notif_warning_body` is neutral ("1 minute left before the shield. Close the app now.") — all 5 locales | catalog check `OK` |

Core after these fixes: `Executed 78 tests, with 0 failures (0 unexpected)` (Swift 6.4.1 Linux/WSL), clean build 0 warnings; catalogs 114 + 2 keys `OK`; `project.yml` `OK`. `CLAUDE_CODE_TODO.md`: only the iOS header count changed (lines 65-76 left to the Lead).

## Review fixes (verdict attempt 1 → attempt 2)
| # | Severity | Issue | Fix | Evidence |
|---|---|---|---|---|
| 1 | major | Re-armed thresholds wrong on iOS 16.0-17.3 | R1: deployment target **iOS 17.4** (`project.yml` `deploymentTarget` + `IPHONEOS_DEPLOYMENT_TARGET`, `Package.swift` `.iOS("17.4")`, README); `ActivityScheduler.makeEvent` always uses `DeviceActivityEvent(..., includesPastActivity: false)`, the `#available` / pre-17.4 path is gone; threshold arithmetic moved to pure `ThresholdPlan` (`components(minutes:)`, `warningTime(minutes:)`) | `ThresholdPlanTests` (2); grep: no `#available`, no `16.0` in `ios/` |
| 2 | major | `AppModel.swift` lacks `import Combine` | `import Combine` in `AppModel.swift` and `ShortsHunterApp.swift` (the only `ObservableObject`/`@Published` files); `import os` added wherever `Log` (`os.Logger`) is used | grep `ObservableObject` / `Log.` vs imports |
| 3 | major | Home "Today" Resisted tile always 0 | R2: tile removed from Home Today (sirens + steps remain); Resisted stays in the 7-day Stats totals; `stats_resisted` still used there (catalog = code, 114 keys) | `HomeView.todayCard`; catalog check `OK` |
| 4 | minor | resync after a grant warning raised a standing shield | `LockSnapshot.grantArmed` remembers whether the armed event is the grant (set when a walk arms the grant; cleared by limits, emergency, thresholds, day start); resync in `.warned` re-arms **1 minute of the same event** (grant or free-time limit — also no fresh free time after a free-time warning); `LockEngine` picks the event name from `grantArmed`; snapshot decoding is tolerant (new field defaults) | `testResyncAfterGrantWarningReArmsOneGrantMinute`, `testResyncAfterFreeTimeWarningReArmsOneLimitMinute`, `testGrantFlagFollowsArmedEvent`, `testSnapshotDecodesWithoutNewerFields` |
| 5 | minor | `update` wrote stale in-memory settings | `update`, `completeOnboarding`, `rerunOnboarding` start from `store.loadSettings()` | `AppModel.swift` |
| 6 | minor | Shield applied fail-open on an undecodable selection | `ShieldController.apply` returns `false` (and logs) when the selection is unreadable or empty; `LockEngine.send` then stops monitoring (no shield, no schedules, snapshot reset) instead of keeping a `.shielded` state — the app shows "protection off / apps missing" | `ScreenTimeAdapters.swift`, `LockEngine.swift` (runtime-only) |
| 7 | minor | Bedtime activity re-armed on every resync/settings change | `LockEngine` no longer arms bedtime; `AppModel` re-arms it only when monitoring (re)starts (`completeOnboarding`, selection from none → some) or when `sleepEnabled` / start / end changed | `AppModel.update`, `applyMonitoring(starting:)` |
| 8 | minor | Emergency history showed > 30 days | Shows `EmergencyLog.prune(entries, now: Date())` sorted newest first | `SettingsView.swift` |
| 9 | minor | Copy promised "midnight" / a language picker | Reworded in all 5 locales: `motion_denied_body`, `onb_motion_skip_warning` ("only an emergency unlock lifts it, or a new day if you have free time"), `settings_language_caption` ("appears if you use more than one language on this iPhone"); `settings_free_time_next_day` updated for R3 | catalog check `OK` |
| 10 | minor | 13 files committed with CRLF; "58 tests" header | Root cause: my edit scripts used `Path.write_text` (CRLF on Windows). All `ios/**` text files rewritten LF, `git add --renormalize`; `git ls-files --eol ios CLAUDE_CODE_TODO.md` → only `i/lf w/lf` (binaries `-text`). TODO header now 76 tests | `git ls-files --eol` |
| 11 | minor (Lead) | Free time waits a day under an unused standing shield | R3: `LockStateMachine.settings(for:)` applies a pending free time at once under an unused standing shield (`unusedStandingShield`: shielded, not counted, usage 0); `settingsChanged` / `resync` then lift the shield and arm the new free time | `testFreeTimeChangeAppliesNowUnderUnusedStandingShield`, `testFreeTimeChangeWaitsWhenShieldFollowsUsage` |
| Q7 | Lead | AppIcon from M12's vector | `ic_launcher_background.xml` + `ic_launcher_foreground.xml` → SVG (viewBox = the 72 dp a launcher shows of the 108 dp canvas) → headless Edge screenshot 1024×1024 → PIL RGB (no alpha) → `AppIcon.png`; checked visually; TODO item removed | `ios/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png` (1024×1024, RGB) |

## Files changed (whole module)
- `ios/project.yml` — XcodeGen spec: app `ShortsHunter` + `ShieldConfigurationExtension`, `ShieldActionExtension`, `ActivityMonitorExtension` (app-extension), local package `ShortsHunterCore`, **iOS 17.4**, Swift 5 mode, entitlements, Info.plist keys (incl. `NSMotionUsageDescription`, `NSExtension` points), shared scheme
- `ios/README.md` — exact Mac build steps, signing, localizations, Family Controls distribution request, platform notes (R1-R3, Q3-Q5)
- `ios/.gitignore` — generated `.xcodeproj`, XcodeGen Info.plists, SwiftPM build dirs
- `ios/ShortsHunterCore/Package.swift` — Foundation-only package (tools 5.10, iOS 17.4 / macOS 13)
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/HunterSettings.swift` — settings, `normalized()`, tolerant decoding, pending free time (`requestFreeTime`, `rolledOver`, `nextFreeTimeMin`)
- `.../LockStateMachine.swift` — `LockState`, `LockEvent` (incl. documented `resync`, `settingsChanged`), `LockEffect`, `NotificationKind`, `LockSnapshot` (+ `grantArmed`, tolerant decoding), `LockEnv`, pure `LockStateMachine.reduce`, `settings(for:env:cfg:)`, `unusedStandingShield`
- `.../ThresholdPlan.swift` — threshold components + warning time (attempt 2)
- `.../StatsMath.swift`, `.../EmergencyLog.swift`, `.../SleepWindow.swift`, `.../SharedStore.swift` — stats/streaks, emergency log (fail-closed), bedtime window + `LocalDay`, store protocol + `WalkProgress` + `UserDefaultsSharedStore`
- `ios/ShortsHunterCore/Tests/ShortsHunterCoreTests/{LockStateMachineTests,CoreHelpersTests,ThresholdPlanTests,TestSupport}.swift` — 78 XCTest cases + fakes
- `ios/Shared/{LockEngine,ScreenTimeAdapters,Notifier}.swift` — engine (fail-closed shield), Screen Time adapters, notifications + local logger
- `ios/ShieldConfiguration/ShieldConfigurationProvider.swift`, `ios/ShieldAction/ShieldActionHandler.swift`, `ios/ActivityMonitor/HunterActivityMonitor.swift` — the 3 extensions
- `ios/ShortsHunter/*.swift` — `ShortsHunterApp` (+ `NotificationRouter`), `AppModel`, `Theme`, `Components` (+ `MotionDeniedCard`), Onboarding/Home/Walk/Stats/Settings views, `ScreenTimeController`, `PedometerSession`, `SirenAudio` (no CallKit)
- `ios/Resources/` — `Localizable.xcstrings` (114 keys), `InfoPlist.xcstrings` (2 keys), `siren.wav`, `Assets.xcassets` (AppIcon from M12's vector), `PrivacyInfo.xcprivacy`
- `ios/SupportingFiles/*.entitlements` — Family Controls + App Group (all 4); time-sensitive notifications (app, ShieldAction, ActivityMonitor)
- `CLAUDE_CODE_TODO.md` — section "iOS (Mac required)"; `docs/reports/M15_report.md` — this report

## Lead decisions
| ID | Decision | Implementation / evidence |
|---|---|---|
| Q1 | Siren counted when usage raises the shield or a start-of-day shield is walked off | `reached` / `walked` (`shieldCounted`); `testThresholdReachedShieldsAndSirens`, `testStandingShieldWalkedOffCountsSiren` |
| Q2 | `resync` is API | Doc comment on `LockEvent.resync`; `testResync*` (7) + `testFirstResyncStartsTheDay` |
| Q3 | Free-time change from the next day roll; steps / grant / bedtime immediately | `pendingFreeTimeMin`, `settings(for:)`, `LockEvent.settingsChanged` (never restarts a running threshold); captions `settings_free_time_pending %lld`, `settings_free_time_next_day`; tests `testFreeTimeRequestWaitsForDayRoll`, `testDayRollAppliesPendingFreeTime`, `testSettingsForEventRollsPendingOnlyOnNewDay`, `testSettingsChanged*` (5) |
| Q4 | Motion denied keeps the shield; Home + Walk explain, Open Settings, emergency hint | `MotionDeniedCard`, `AppModel.motionUnavailable`; no siren on the walking screen |
| Q5 | No CallKit | `SirenAudio` relies on `AVAudioSession` interruptions (doc comment) |
| Q6 | Key alignment by M17/M18 | — |
| Q7 | AppIcon from M12's vector | Done in attempt 2 (see review fixes) |
| R1 | iOS 17.4, always `includesPastActivity: false` | Review fix 1 |
| R2 | No Resisted tile on iOS Home Today | Review fix 3 |
| R3 | Free time applies at once under an unused standing shield | Review fix 11 |

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| AC1 project.yml | 4 targets + `packages: ShortsHunterCore` dependency in each; deployment iOS 17.4 (R1 replaces the spec's 16.0); `CODE_SIGN_ENTITLEMENTS` → `SupportingFiles/*.entitlements` (family-controls + `group.com.shortshunter.app`); `NSMotionUsageDescription` localized via `InfoPlist.xcstrings`; README "Build on a Mac" steps 1-7. PyYAML parse + structural check (targets, bundle ids, extension points, principal classes exist in sources, every source path exists, entitlements plist content, 17.4) → `OK` | PASS (generation/build runtime-only: no Mac) |
| AC2 core Foundation-only, ≥ 25 tests | Only `import Foundation` in `Sources/`. 78 XCTest cases: `LockStateMachineTests` 50 (dayRolled ×7, warning ×3, threshold/grant ×5, steps ×4, emergency/strict ×8, bedtime ×3, resync ×9, grant flag ×1, free-time change/settingsChanged ×8, R3 ×2), `SettingsTests` 6, `SleepWindowTests` 5, `EmergencyLogTests` 5, `StatsMathTests` 6 (stats, streak), `PersistenceTests` 4, `ThresholdPlanTests` 2. **Run:** Swift 6.4.1 (Linux, WSL) `swift test` → `Executed 78 tests, with 0 failures (0 unexpected)`; clean `swift build --build-tests` → 0 warnings | PASS (verified) |
| AC3 every mapping row has iOS code | "Android → iOS mapping" below | PASS (runtime-only behavior logged) |
| AC4 P1/P2/P4 | Grep over `ios/**/*.swift`: no `URLSession`, `URLRequest`, `NWConnection`, `Network`, analytics, `WKWebView`, `performAction`, CallKit; no third-party packages. P2: only opaque `FamilyActivitySelection` tokens stored; system-rendered `Label(token)`. P4: any `AVAudioSession` interruption stops the siren and a call blocks activating it; `WalkView` stops it on leaving / backgrounding (E1) | PASS (audio behavior runtime-only) |
| AC5 String Catalog | 114 catalog keys = 114 keys used in code; every key en, ko, ja, zh-Hans, zh-Hant `translated`; placeholder parity per locale/plural; glossary checks (05 §5) → `OK`; 29 keys share Android names with identical en/ko copy | PASS |
| AC6 Theme / shield / symbols | `Theme.swift` = 04 §2 hex values; no color literal elsewhere; shield `alertSiren` background, white text/icon, white primary button; SF Symbols only; AppIcon from the M12 vector, 1024 px RGB | PASS |
| AC7 TODO "iOS (Mac required)" | xcodegen generate, build each target, tests, signing, device checks (authorization, picker, threshold callbacks + warning, re-armed thresholds on 17.4, shield card/buttons, notification sound, siren P4, pedometer background count, emergency path, extension `startMonitoring`, bedtime, day roll, free-time change, motion denied, languages/dark mode), Family Controls distribution request | PASS |

## Android → iOS mapping (AC3)
| Android | iOS implementation |
|---|---|
| Shorts/Reels/TikTok detected | Apps picked in `FamilyActivityPicker` (`OnboardingView` step 5, `SettingsView`), tokens stored (`SelectionCodec`); threshold event on them (`ActivityScheduler.startDaily`, `includesPastActivity: false`), `HunterActivityMonitor.eventDidReachThreshold` → `thresholdReached` |
| Free time 0-120 min (D8), 0 = shield at start | `HunterSettings.freeTimeMin` + Settings slider (next day, or at once under an unused standing shield — Q3/R3); `LockStateMachine.armLimit`: none left outside bedtime → standing shield, else threshold of the remaining minutes |
| Vibration + warning card, N s to leave | `ThresholdPlan.warningTime` (1 min for thresholds ≥ 2 min) → `eventWillReachThresholdWarning` → `thresholdWarning` → time-sensitive "Caught you watching Shorts!" |
| Siren until N steps walked | `reached()` → `applyShield` + siren card (`ShieldConfigurationProvider`) + siren notification (`siren.wav`); walking-screen siren loop (`SirenAudio`, `.playback`) until done or left |
| Walk N steps; D3 → warning again | `PedometerSession` from the walk start, re-queried on foreground; `WalkProgress.consume` → `stepsWalked`; at 0: `removeShield` + grant event (`grantArmed`) of `unlockGrantMin` → warning → `grantUsed` → shield again |
| E6 steps unavailable | Platform difference (Q4): shield stays; `MotionDeniedCard` on Home and Walk; no siren |
| Emergency unlock 3/day + 30 min strict | Shield secondary button → `ShieldActionHandler` → `emergencyUnlock` → `removeShield`, `recordEmergency`, strict 30 min, next limit 1 min; fail-closed on unreadable log |
| Sleep window (no siren) | `LockEnv.inSleepWindow`: thresholds → `notify(.sleep)` only; bedtime activity → `sleepStarted` / `sleepEnded` |
| E1/E2 screen off / calls (P4) | `AVAudioSession` interruption stops the siren; `WalkView` stops on `scenePhase != .active`; Phone/emergency never shielded |
| Stats + streak (D10) | Reducer `StatsDelta` → `StatsHistory` (90 days, App Group); `StatsView` (7-day bars, totals incl. Resisted, streaks); Home today (sirens, steps, emergency) + streak (R2) |

## Verify
- Android Gradle build: not applicable — M15 changes no Android file (`ios/`, `CLAUDE_CODE_TODO.md`, this report).
- Core (Swift 6.4.1-RELEASE, x86_64-unknown-linux-gnu, via WSL; package copied to `/tmp/shcore`):
  - `swift test` → `Executed 78 tests, with 0 failures (0 unexpected)`
  - clean `swift build --build-tests` → `Build complete!`, 0 warnings / 0 errors
- String Catalogs: valid JSON; script → `catalog keys: 114, used keys: 114, InfoPlist keys: 2` / `OK: no issues`.
- `project.yml`: PyYAML parse + structural check → `OK: project.yml structure valid`.
- Line endings: `git ls-files --eol ios CLAUDE_CODE_TODO.md` → all text `i/lf w/lf`.
- iOS-framework code: **UNVERIFIED** (no Xcode/iOS SDK on Windows), logged in TODO.

## Design system checklist (04 §8, items that apply)
- §8.1 no color literal outside `Theme.swift`; §8.3 all visible strings from the catalog (numbers only via `Text(verbatim:)`).
- §8.4 one control per `HunterSettings` field (free time incl. pending state, steps, grant, Sleep mode + times); §8.5 every number shown is live: Home Today = sirens, steps walked, emergency unlocks (Resisted only in Stats totals, R2).
- §8.7 shared copy keys, tokens, screen order (Home → Stats → Settings; onboarding order); §8.8 onX-on-X pairs incl. `MotionDeniedCard` (`onErrorContainer` on `errorContainer`).
- §1.1 emergency button hidden when none are left; SF Symbols only; emoji only in the siren title and streak value.

## Localization checklist (05 §2-§3)
- 114 + 2 keys × en, ko, ja, zh-Hans, zh-Hant (`translated`, `extractionState: manual`); attempt 2 rewords `motion_denied_body`, `onb_motion_skip_warning`, `settings_language_caption`, `settings_free_time_next_day`.
- English plurals for the 3 counts that can be 1; positional placeholders where ja reorders; locale-aware dates and weekday labels; voice ko 해요체, ja です/ます, zh 你.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Xcode project generation, compiling the 4 targets, signing, and all device behavior (authorization, picker, threshold/warning callbacks and re-armed thresholds on iOS 17.4, shield card/buttons, notification sound, siren P4, pedometer background count, emergency path, extension `startMonitoring`, bedtime/day-roll callbacks, free-time change, motion-denied card, fail-closed shield, localization, dark mode).

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
| ID | Check | Expected |
|---|---|---|
| iOS-1 | Fresh install (iOS 17.4+) → onboarding; deny then approve Screen Time | Next disabled until approved |
| iOS-2 | Free time 2 min, use a picked app | Warning ~1 min before; at 2 min siren notification + red siren card |
| iOS-3 | Free time 0 after setup | Picked apps shielded immediately, no notification |
| iOS-4 | Shield → "Walk to unlock" | App closes, notification; tap → walking screen, siren loops (also on silent) |
| iOS-5 | Walk with screen locked, then unlock | Counter catches up, no double count; at 0 shield lifts, "Unlocked for 10 min" |
| iOS-6 | After 30+ min of use today, walk off a shield and use the app | Grant lasts the full 10 minutes (no immediate re-shield); warning 1 min before its end, then shield |
| iOS-7 | Incoming call / leave walking screen / lock | Siren stops immediately; shield stays |
| iOS-8 | Emergency unlock ×4 in one day | 1-3 lift the shield (history in Settings, last 30 days); button hidden after 3; shield again after 1 more minute of use within 30 min |
| iOS-9 | Bedtime 23:00-07:00, reach free time at 23:30 | Only "It's bedtime" notification, no shield |
| iOS-10 | Midnight | Shields drop, full free time (pending change applied); stats roll; streak counts siren-free days |
| iOS-11 | Free time 0, shielded, not unlocked today → set free time 20 | Shield lifts at once, 20 min free time armed; after any use/unlock a change shows "starts tomorrow" |
| iOS-12 | Deny Motion & Fitness, get shielded | Red card on Home and Walk with Open Settings + emergency hint; no siren; shield stays |
| iOS-13 | Corrupt / empty app selection while a shield is due | No shield claimed: Home "Protection is off", setup asks for apps |
| iOS-14 | Languages ko/ja/zh-Hans/zh-Hant, dark mode | All screens, shield, notifications translated and readable |

## Open questions / assumptions
1. An app-selection change (`resync`) still restarts a running threshold with the new tokens, so minutes used in that segment are not deducted (Screen Time limitation).
2. After a warning, a resync re-arms 1 minute (not the remaining grant/free time): the warning means less than a minute was left.
3. Shield cards are static (no 500 ms flash; `alertSirenFlash` unused on iOS) and may be cached until shown again.

## blocked_by
- none

## contract_change_request
- none
