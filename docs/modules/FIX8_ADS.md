# FIX8 — AdMob banner ads (human request 2026-10-23, P1 revised → D16)

Source: the human chose "add AdMob ads now" (bottom of the app) over "launch without ads", after being told it
changes P1, the privacy policy, data safety, listing and disclosures. Binding: `docs/00_PROJECT_OVERVIEW.md` P1 + D16.

## Lead decisions
- L-AD1 Placement: one **anchored adaptive banner** at the bottom of **Home, Stats and Settings** only (inside the
  Activity, above the navigation bar inset). Never in the alert overlay, onboarding, any service window, or over other
  apps. No interstitial / rewarded / app-open ads.
- L-AD2 Consent: UMP (`com.google.android.ump`) runs when the user first reaches Home after onboarding (never during
  onboarding) and on later app starts; `MobileAds.initialize` runs once, only after `canRequestAds()` is true. Settings
  shows a "Privacy options" row only when `privacyOptionsRequirementStatus == REQUIRED`; it opens
  `showPrivacyOptionsForm`.
- L-AD3 Requests: `RequestConfiguration` with `maxAdContentRating = MAX_AD_CONTENT_RATING_PG`; child-directed /
  under-age tags unspecified (the app is not for children; target audience 13+ is set in Play, FA2).
- L-AD4 Layout: while ads can be requested the banner slot reserves the adaptive banner height (no layout jump when
  the ad arrives); when ads cannot be requested (consent not obtained, UMP error) or the ad fails to load, the slot
  collapses to 0 (no empty box). Slot background = surface token, 1 dp outline-variant top divider.
- L-AD5 Isolation (P1/P2): ad/UMP calls only in `ui/ads/**`, `MainActivity.kt` (consent start) and the three screens'
  slot. Nothing from `detect/**`, `alert/**`, `effects/**`, `stats/**`, `settings/**` is passed to an ad request
  (no custom targeting, no keywords, no content URL). Our code still makes no network calls.
- L-AD6 IDs: `BuildConfig.ADMOB_BANNER_ID` (debug = Google test unit; release from `admob.properties`, Lead).
- L-AD7 (FA1 question, exception to 01 §2): `MobileAds.initialize` runs on a background thread (Google's
  recommendation against ANRs), still once and only after `canRequestAds()`; observed state is published on main.
  Accepted: consent is requested once per app process; a banner that failed to load stays hidden until the screen is
  opened again (no timed retry).
- iOS: no ads (parity gap, accepted, D16).

## Lead already did (do not edit)
`gradle/libs.versions.toml` (play-services-ads **24.9.0** — 25.x needs Kotlin 2.3 metadata, follow-up; UMP 4.0.0),
`app/build.gradle.kts` (deps, `manifestPlaceholders["admobAppId"]`, `BuildConfig.ADMOB_BANNER_ID`), manifest
`com.google.android.gms.ads.APPLICATION_ID` meta-data, docs 00 (P1, D16) / 01 (ownership) / REVIEWER_GUIDE A /
`CLAUDE.md` hard rules.

## FA1 — M17 + `ui/ads/**` (owns: `ui/ads/**` + tests, `MainActivity.kt`, `ui/home/**`, `ui/stats/**`,
`ui/settings/**`, `res/values*/strings_settings.xml` incl. ja / zh-Hans / zh-Hant for the keys it adds or changes)
1. `ui/ads/`: consent gatherer (L-AD2: request update → load/show form if required → init once; exposes
   `canRequestAds` and `privacyOptionsRequired` as Compose-observable state; idempotent across recreations), the
   `AdBanner` composable (`AndroidView` + `AdView`, adaptive size from the available width, `loadAd` once per
   composition when allowed, `destroy()` on dispose, `pause/resume` with the lifecycle), L-AD3 configuration.
2. Home / Stats / Settings: banner as the Scaffold bottom bar (or equivalent) honouring `navigationBars` insets; no
   content hidden behind it (scrollable content padded). Home must get a Scaffold/slot if it has none.
3. Settings: "Privacy options" row (L-AD2); replace `settings_offline` ("No internet permission — everything stays on
   this device") with a true statement: screen data, stats and settings stay on this device; ads come from Google
   AdMob. All 5 locales, glossary of `docs/05_LOCALIZATION.md`.
4. Tests: pure helpers (e.g. slot state from `canRequestAds` / load result per L-AD4; screens that may show ads);
   SDK wiring by review (state it in the report).
5. Gates: `local_verify.sh`, `l10n_check.py --strict-identical`, `design_audit.sh` clean; grep proves L-AD5.
6. Runtime rows (report): debug build shows Google **test** banners at the bottom of Home/Stats/Settings, never in
   onboarding or the overlay; consent form with UMP debug geography EEA (`ConsentDebugSettings`, test device hash
   from logcat — debug only, never in release); Privacy options row appears then and opens the form; airplane mode →
   slot collapses, app and alert work; rotation / dark mode; siren + overlay unaffected while a banner is loaded.

## FA2 — M18 (owns `docs/release/**`; re-assigned: `onb_a11y_not_stored` in all 5 `strings_onboarding.xml`)
1. Privacy policy ×5: new Ads section (Google AdMob/UMP: advertising ID, app set ID, IP address → approximate
   location, ad interactions, diagnostics; purposes advertising, analytics, fraud prevention; TLS; consent in
   EEA/UK/CH + US states; ad ID reset/delete in Android settings; link to Google's partner-sites policy). Keep: screen
   information, stats and settings never leave the device. Remove every "no internet permission / no data collected /
   no ads" statement for Android (iOS statements stay true — keep them, scoped to iOS).
2. `play_listing_draft.md`: Android copy ("contains ads", no "no ads / no internet"), Data safety table per Google's
   current AdMob disclosure page (look it up, cite URL + access date), ads declaration = Yes, target audience 13+.
3. `accessibility_declaration.md`: accessibility data never transmitted; INTERNET exists only for the AdMob SDK on the
   app's own screens; ads never use accessibility data. `closed_testing.md`: ads = Yes; AdMob account + app-ads.txt
   step (same static site as the privacy policy). `runtime_test_plan.md`: FA1 runtime rows.
4. `onb_a11y_not_stored` ×5: drop "This app has no internet permission"; say screen information is never sent
   anywhere and the internet is used only for ads on the app's own screens.
5. `python docs/release/check_release_docs.py` 0 findings (update its rules if they assert "no INTERNET"),
   `l10n_check.py --strict-identical` 0 errors.

Gate (each): `bash tools/verify/local_verify.sh` green. Reports: `docs/reports/FA1_report.md`, `docs/reports/FA2_report.md`.
