# FA1 Agent Report — attempt 1 (+ L-AD7 follow-up)

Branch: `wave8/FA1` · Goals served: D16 (FIX8 ads), P1 (revised) · Spec: `docs/modules/FIX8_ADS.md` §FA1, L-AD1..6; L-AD7 (Lead answer, background
`MobileAds.initialize`)

## Files changed
- `app/src/main/java/com/shortshunter/app/ui/ads/AdSlot.kt` — new, pure: `BannerLoad`, `BannerSlot`, `bannerSlot()`
  (L-AD4), `ConsentGate` (one consent request per process, SDK init started once after `canRequestAds`, banners
  allowed only after the init returned and while consent holds), `ConsentDebugOptions`
  + `consentDebugOptions()` (debug-only EEA geography from launch extras `ump_debug_eea` / `ump_test_device`).
- `app/src/main/java/com/shortshunter/app/ui/ads/AdsConsent.kt` — new: process-wide UMP gatherer
  (`requestConsentInfoUpdate` → `loadAndShowConsentFormIfRequired` → `MobileAds.setRequestConfiguration(PG)` +
  `MobileAds.initialize` once on an `ads-init` background thread, completion posted to the main looper — L-AD7); `canRequestAds` / `privacyOptionsRequired` as `StateFlow`; `showPrivacyOptions(context)`.
- `app/src/main/java/com/shortshunter/app/ui/ads/AdBanner.kt` — new: `AdBanner()` composable (anchored adaptive size
  from `BoxWithConstraints.maxWidth`, surface slot + 1 dp outline-variant divider, `AndroidView` + `AdView`, one
  `loadAd` per composition, pause/resume via one `LifecycleEventObserver`, `destroy()` in `onDispose`).
- `app/src/main/java/com/shortshunter/app/MainActivity.kt` — consent start (`AdsConsent.gather`) once
  `onboardingDone`; debug-only `ConsentDebugOptions` from the launch intent.
- `app/src/main/java/com/shortshunter/app/ui/home/HomeScreen.kt` — body wrapped in a `Scaffold(bottomBar = AdBanner)`,
  content padded by `innerPadding` (re-indent only otherwise).
- `app/src/main/java/com/shortshunter/app/ui/stats/StatsScreen.kt` — `bottomBar = { AdBanner() }`.
- `app/src/main/java/com/shortshunter/app/ui/settings/SettingsScreen.kt` — `bottomBar = { AdBanner() }`; About:
  `settings_privacy_note` caption + "Privacy options" `NavRow` only while `privacyOptionsRequired`.
- `app/src/main/res/values{,-ko,-ja,-b+zh+Hans,-b+zh+Hant}/strings_settings.xml` — `settings_offline` removed,
  `settings_privacy_note` + `settings_privacy_options` added (5 locales).
- `app/src/test/java/com/shortshunter/app/ui/ads/AdSlotTest.kt` — new, 10 tests.
- `CLAUDE_CODE_TODO.md` — 5 FIX8 FA1 device rows appended under "Runtime checks".

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| L-AD1 banner at the bottom of Home / Stats / Settings only | `AdBanner()` is referenced only in the three screens' `bottomBar` (grep below); onboarding, overlay (`effects/**`) and the service untouched; runtime row R1 | done (code) / runtime |
| L-AD1 no interstitial / rewarded / app-open | only `AdView` used; grep `InterstitialAd\|RewardedAd\|AppOpenAd` → 0 hits | done |
| L-AD2 UMP after onboarding, never during | `MainActivity`: `if (it.onboardingDone) LaunchedEffect(Unit) { AdsConsent.gather(...) }` | review / runtime R2 |
| L-AD2 request once per process, idempotent across recreations | `AdSlotTest.consentGate_requestsOncePerProcess`; `gather` re-publishes stored state on every call | done |
| L-AD2 `MobileAds.initialize` once, only after `canRequestAds()` | `AdSlotTest.consentGate_initializesOnlyAfterCanRequestAds_andOnlyOnce`; `AdsConsent.publish` → `gate.update` | done |
| L-AD7 initialize on a background thread; UI state published on main; ad load / AdView / UMP forms on main | `AdsConsent.startInitialization` (`thread(name = "ads-init")` → `Handler(mainLooper).post { _canRequestAds.value = gate.onInitialized() }` only when `initializeSafely` reports success; an exception is logged, never rethrown, and the slot stays collapsed), KDoc "L-AD7, FIX8"; `AdSlotTest.consentGate_adsAllowedOnlyAfterBackgroundInitReturned_andWhileConsentHolds`, `consentGate_initReturningWithoutConsent_allowsNothing`, `initializeSafely_reportsSuccess`, `initializeSafely_swallowsAndReportsFailure` | done |
| L-AD2 Privacy options row only when `REQUIRED`, opens `showPrivacyOptionsForm` | `SettingsScreen` About row behind `AdsConsent.privacyOptionsRequired`; `AdsConsent.showPrivacyOptions` | review / runtime R2 |
| L-AD3 `MAX_AD_CONTENT_RATING_PG`, child / under-age tags unspecified | `AdsConsent.startInitialization` (only `setMaxAdContentRating`; no `setTagFor*` on either SDK) | review |
| L-AD4 slot reserves height while allowed; collapses without consent / on failed load | `AdSlotTest.bannerSlot_reservedWhileAdsAllowed_untilLoadFails`, `bannerSlot_hiddenWithoutConsent_whateverTheLoadState`; `AdBanner` returns before composing anything while `!canRequestAds` | done / runtime R3 |
| L-AD4 surface background, 1 dp outline-variant top divider | `AdBanner`: `background(colorScheme.surface)`, `HorizontalDivider(1.dp, outlineVariant)` | review |
| L-AD5 ad/UMP code only in `ui/ads/**`, `MainActivity.kt`, three screens' slot; no targeting | grep below; `AdRequest.Builder().build()` with nothing added; grep `addKeyword\|setContentUrl\|setNeighboringContentUrls\|addNetworkExtras\|setCustomTargeting` → 0 hits | done |
| L-AD6 banner ID from `BuildConfig.ADMOB_BANNER_ID` | `AdBanner.BannerView` `adUnitId = BuildConfig.ADMOB_BANNER_ID` | done |
| Item 1 adaptive size from available width; `destroy()` on dispose; pause/resume | `getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, maxWidth)`, `key(adSize)` → new `AdView` per size; one `DisposableEffect` (observer removed + `destroy()` exactly once — wiki lesson compose-lifecycle-double-dispose) | review / runtime R4 |
| Item 2 navigationBars insets; no content behind the banner | the root `Box(...safeDrawingPadding())` in `MainActivity` (unchanged) already keeps every screen, and so the `bottomBar`, above the navigation bar; each screen's scroll column applies `Scaffold` `innerPadding`, which includes the banner height | review / runtime R1 |
| Item 2 Home gets a Scaffold | `HomeScreen`: `Scaffold(bottomBar = { AdBanner() })` | done |
| Item 3 true statement replaces `settings_offline`, 5 locales, glossary | `settings_privacy_note` (Stats/Settings glossary terms: 통계/설정, 統計/設定, 统计/设置, 統計/設定); l10n check below | done |
| Item 5 gates | Verify section | done |
| Debug geography EEA debug-only (item 6) | `AdSlotTest.consentDebugOptions_neverInRelease`, `consentDebugOptions_debugOnlyWhenEeaAsked`; `MainActivity` passes `BuildConfig.DEBUG` | done |

SDK wiring (UMP calls, `AdView` lifecycle, `MobileAds` init) is verified by review + runtime rows only, as the spec
allows (no mocking libraries; the SDKs cannot run in JVM unit tests). API signatures were checked with `javap` against
`play-services-ads-api-24.9.0` and `user-messaging-platform-4.0.0` from the Gradle cache. The only off-main work is
the `MobileAds.initialize` call (L-AD7); `setRequestConfiguration` runs on main before the thread starts.

L-AD5 grep (`grep -rlnE "com\.google\.android\.(gms\.ads|ump)|AdsConsent|AdBanner" app/src/main/java`):
`MainActivity.kt`, `ui/ads/AdBanner.kt`, `ui/ads/AdsConsent.kt`, `ui/home/HomeScreen.kt`, `ui/settings/SettingsScreen.kt`,
`ui/stats/StatsScreen.kt` — nothing in `detect/**`, `alert/**`, `effects/**`, `stats/**`, `settings/**`.

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines:
  - `== unit tests: 453/453 passed, 0 failures, 0 errors, 0 skipped` (10 new in `AdSlotTest`)
  - `== lint: 0 errors, 8 warnings` (all `AndroidGradlePluginVersion` / `GradleDependency` notices in Lead-owned Gradle files)
  - `== kotlin warnings: 0`
  - `BUILD SUCCESSFUL`
- `python tools/verify/l10n_check.py --strict-identical` → `165 translatable keys … 0 errors, 0 warnings`
- `bash tools/verify/design_audit.sh` → `== design audit: clean`
- `python docs/release/check_release_docs.py` → `0 findings` (not my gate; run to show nothing broke)

## Design system checklist (04 §8, items that apply)
- 1 no color literals: slot uses `colorScheme.surface` / `outlineVariant` tokens only.
- 2 screens stay in `ShortsHunterTheme`; Settings' new row is the §5 `NavRow`; Stats/Settings keep `AppTopBar`.
- 3 no literal text: the only new visible strings are resources; the ad itself is SDK-rendered.
- 04 §1 design = function: the "Privacy options" row is hidden unless UMP requires it (no dead control); the slot
  never shows an empty box (L-AD4).
- 04 §1.2 calm app: banner sits on the neutral surface with a quiet divider, no alert colors.
- 8 dark mode: tokens resolve per scheme; runtime row R4.

## Localization checklist (05 §2-§3, if strings changed)
- keys added (en + ko + ja + zh-Hans + zh-Hant, per spec item 3 ownership): `settings_privacy_note`,
  `settings_privacy_options`; removed: `settings_offline` (all 5; no other reference in code, iOS or release docs).
- en: "Screen information, stats and settings stay on this device. Ads come from Google AdMob." / "Privacy options".
- ko: "화면 정보, 통계, 설정은 이 기기 밖으로 나가지 않아요. 광고는 Google AdMob에서 제공해요." (해요체) / "개인정보 보호 옵션".
- ja: "画面の情報、統計、設定はこの端末の外に出ません。広告は Google AdMob が配信します。" / "プライバシー オプション".
- zh-Hans: "屏幕信息、统计和设置都只保留在这台设备上。广告由 Google AdMob 提供。" / "隐私选项".
- zh-Hant: "螢幕資訊、統計和設定都只保留在這部裝置上。廣告由 Google AdMob 提供。" / "隱私權選項".
- no placeholders / plurals; glossary Stats / Settings terms used in every locale.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Banner rendering, consent form, Privacy options form, offline collapse, config changes, alert coexistence — R1-R5.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- R1 Debug build, setup done → a Google test banner ("Test Ad") at the bottom of Home, Stats and Settings, above the
  navigation bar, 1 dp divider; none in setup (incl. "Run setup again") or the alert overlay; last item of each
  screen scrolls fully above the banner. On the first screen of a process the slot appears once (0 → banner height)
  when the background `MobileAds.initialize` returns (L-AD7); later screens reserve the height at once.
- R2 Consent EEA: `adb shell am force-stop com.shortshunter.app`, then
  `adb shell am start -n com.shortshunter.app/.MainActivity --ez ump_debug_eea true` (phone: add
  `--es ump_test_device <hash>` from the UMP logcat "addTestDeviceHashedId" line) → consent form on Home, never in
  setup; afterwards Settings › About shows "Privacy options" and it opens the form; fresh form needs
  `adb shell pm clear com.shortshunter.app`; a release build ignores the extras.
- R3 Airplane mode (and a first EEA-debug start offline after `pm clear`, consent never obtained) → no banner, no
  empty box; app, warning, siren and walk-off work; back online + reopen the screen → banner loads.
- R4 With a banner shown: rotation, dark-mode switch, app-language change on each of the three screens → no crash,
  banner reloads at the new width, no layout jump when the ad arrives (only the one-time 0 → banner height step when
  the background init returns on a process's first screen, see R1); rotate while the consent form is shown → no
  crash, ads load on the next start at the latest.
- R5 With a banner loaded on Home, open Shorts → warning, siren and overlay as before; call / screen-off still stop
  the siren (P4); no banner over other apps.

## Open questions / assumptions
- Resolved by the Lead: L-AD7 — `MobileAds.initialize` on a background thread (implemented above; documented as an
  exception to 01 §2 in the `AdsConsent` KDoc).
- Accepted by the Lead: consent is requested once per process ("app start" = process start; a recreated activity only
  re-reads the stored state; if the activity dies between the info update and the form, the form is shown on the
  newest live activity, else skipped until the next process start, R4).
- Accepted by the Lead: a failed load collapses the slot until the screen is composed again (spec: `loadAd` once per
  composition); no timed retry.
- Assumption: debug EEA testing uses launch extras (debug builds only) instead of a code constant, so no edit is
  needed for the runtime test; emulators are UMP test devices by default, phones need the logged hash.
- Forwarded to FA2 by the Lead (Data safety): the merged manifest now also has `ACCESS_NETWORK_STATE`,
  `com.google.android.gms.permission.AD_ID`, `ACCESS_ADSERVICES_AD_ID`, `ACCESS_ADSERVICES_ATTRIBUTION`,
  `ACCESS_ADSERVICES_TOPICS` (from play-services-ads), besides `INTERNET`.

## blocked_by
- none

## contract_change_request
- none
