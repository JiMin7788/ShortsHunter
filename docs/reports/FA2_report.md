# FA2 Agent Report — FIX8 attempt 1 (release docs for AdMob + disclosure line)

Branch: `wave8/FA2` (from main `8163e63`) · Goals served: G5 (release readiness), G1 (disclosed behaviour matches the
app) · Spec: `docs/modules/FIX8_ADS.md` §FA2 (Lead decisions L-AD1..L-AD6), `docs/00_PROJECT_OVERVIEW.md` P1 (revised)
+ D16. Not legal advice; everything not verifiable from Google's pages or the build is marked `<VERIFY>`.

## Files changed
- `app/src/main/res/values{,-ko,-ja,-b+zh+Hans,-b+zh+Hant}/strings_onboarding.xml` — `onb_a11y_not_stored` only
  (re-assigned key): "never sent off your device. This app has no internet permission." → "never sent anywhere. This
  app uses the internet only for ads on its own screens." (ko `어디로도 전송되지 않습니다. 이 앱은 앱 자체 화면의 광고에만
  인터넷을 사용합니다.`, ja `どこにも送信されることはありません。このアプリがインターネットを使うのは、アプリ自身の画面に表示する広告のためだけです。`,
  zh-Hans `绝不会发送到任何地方。本应用只为在自己的页面上显示广告而联网。`, zh-Hant `絕不會傳送到任何地方。本應用程式只為了在自己的畫面上顯示廣告而使用網際網路。`).
- `docs/release/accessibility_declaration.md` — FIX8 header note (resubmit); §2 justification ("never sends screen
  information anywhere; only network use = AdMob banner on the app's own screens; overlay never contains ads"); new
  §2a "Ads and the network" (merged permissions and their origin, no ad code in the service, L-AD5 isolation, no ads in
  overlay/onboarding); §3 "collect or share" answer without "no INTERNET"; resubmission note; §4.1-§4.5
  `onb_a11y_not_stored` verbatim; §5 video step 10 (banner only on own screens).
- `docs/release/privacy_policy_{ko,en,ja,zh-Hans,zh-Hant}.md` — §1 summary rewritten (screen info / stats / settings
  never leave the device; Android ads; iOS no ads, no network); §2 "none of this is given to the ad SDKs"; §4 replaced
  by "Android: ads (Google AdMob) and sharing" (data types and purposes exactly as Google's disclosure page, TLS,
  what is never given to Google, consent EEA/UK/CH + US states, Settings > Privacy options, ad-ID reset/delete,
  partner-sites + Google privacy links, US "sale/sharing" note); §5 ad-data retention; §6 permission rows for the
  merged ad-SDK permissions, "no internet permission" removed; §7 children (13+, PG ads); sources [G1]-[G3]. iOS
  statements kept and scoped to iOS.
- `docs/release/play_listing_draft.md` — copy rule for FIX8; Play short descriptions ×5 without "no internet"; Android
  "Privacy" block ×5: "screen info, stats, settings never leave your phone" + "Contains ads" line; screenshot note;
  App Store notes: iOS has no ads (unchanged copy); §4 content rating / target audience 13+ / ads declaration Yes;
  §5 Data safety rewritten from Google's AdMob disclosure (types, collected+shared, purposes, TLS, deletion,
  not-declared on-device data, expected merged permission list with library origin); §6 Ads = Yes, Advertising ID,
  Target audience rows; sources [S7]-[S11].
- `docs/release/closed_testing.md` — requirements rows (ads, app-ads.txt, consent messages); A3 site with root
  control; A5 AdMob account + ad unit + `admob.properties` + publish EEA and US-state messages; A6 app-ads.txt on
  the same static site + Play "Developer website"; C2 permission check against the §5 list (was "no INTERNET");
  C3 ads = Yes, advertising ID, target audience, declaration resubmission; risks: ads policy (banner next to
  navigation); sources [S9]-[S13].
- `docs/release/runtime_test_plan.md` — new §v1.12 FIX8 (FIX8-1..FIX8-9), pass criteria renumbered §v1.13 (no live
  references, same as FP2 did) with FIX8 blocking rows; D1-D16 in the header.
- `docs/release/check_release_docs.py` — **unchanged**: none of its rules asserts "no INTERNET" (it checks overlay
  lengths, glossary, listing limits and the §4 disclosure). Its disclosure check covers the changed string.

## Acceptance criteria → evidence
| AC (FIX8 §FA2) | Evidence | Status |
|---|---|---|
| 1 Privacy policy ×5: Ads section (ad ID, app set ID, IP → approximate location, interactions, diagnostics; advertising / analytics / fraud prevention; TLS; consent EEA/UK/CH + US states; ad-ID reset/delete; partner-sites link) | `privacy_policy_*.md` §4 table + bullets; [G1] https://developers.google.com/admob/android/privacy/play-data-disclosure, [G2] https://policies.google.com/technologies/partner-sites (both accessed 2026-10-23) | done |
| 1 Keep "screen information, stats and settings never leave the device" | §1 first bullet, §2 table column unchanged ("No"), §2 new bullet, §4 "never given" bullet (×5) | done |
| 1 Remove Android "no internet / no data collected / no ads"; keep iOS statements scoped to iOS | grep of the five policies: no "no internet permission" / "collects no data" for Android remain; iOS bullet in §1, §3 unchanged, §6 "iOS app requests no network access" | done |
| 2 Listing: "contains ads", no "no ads / no internet" (Android); Data safety per Google's page with URL + date; ads = Yes; target audience 13+ | `play_listing_draft.md` §1.x privacy blocks + short descriptions; §4; §5 (quotes [S7], "Last updated 2026-10-22 UTC", accessed 2026-10-23); §6. App Store copy keeps "no ads / no network" (true on iOS, D16) | done |
| 3 Declaration: accessibility data never transmitted; INTERNET only for AdMob on own screens; ads never use a11y data | `accessibility_declaration.md` header, §2, §2a, §3 | done |
| 3 closed_testing: ads = Yes; AdMob account + app-ads.txt step (same static site as the policy) | `closed_testing.md` §1 rows, A3, A5, A6, C2, C3; app-ads.txt rules from https://support.google.com/admob/answer/9363762 | done |
| 3 runtime_test_plan: FA1 runtime rows | §v1.12 FIX8-1..FIX8-6 = FA1 item 6 (test banners on the 3 screens, never onboarding/overlay; UMP EEA debug geography + Privacy options; collapse on decline/failure; airplane mode; rotation/dark mode; siren + overlay unaffected) + FIX8-7..9 (copy, release manifest/IDs, app-ads.txt) | done |
| 4 `onb_a11y_not_stored` ×5: drop "no internet permission"; never sent anywhere; internet only for ads on the app's own screens | 5 resource files; `accessibility_declaration.md` §4 verbatim (checker: 85 strings compared, 0 mismatches) | done |
| 5 `check_release_docs.py` 0 findings; `l10n_check.py --strict-identical` 0 errors | see Verify | done |

Data-safety mapping note: Google's page lists the data in prose (IP address, user product interactions, diagnostic
information, device and account identifiers), not with Console labels. I mapped them to Location › Approximate
location, App activity › App interactions, App info and performance › Diagnostics and Device or other IDs, each marked
`<VERIFY>`. "Ephemeral", "required/optional" and deletion requests are not on Google's page, so the drafted answers
(not ephemeral, required, no deletion option) are marked `<VERIFY>`. I invented no data types.

## Verify
- `bash tools/verify/local_verify.sh` (worktree, JDK 21):
  `== unit tests: 443/443 passed, 0 failures, 0 errors, 0 skipped` · `== lint: 0 errors, 7 warnings` (all
  `AndroidGradlePluginVersion` / `GradleDependency` in Lead-owned `gradle/libs.versions.toml` and
  `gradle-wrapper.properties`, none in FA2 files) · `== kotlin warnings: 0` · `BUILD SUCCESSFUL in 44s`
- `python docs/release/check_release_docs.py` → `== release docs check: 0 findings` (disclosure 85/85, no
  wrong-script characters; listing limits OK, e.g. Play short descriptions ko 56 / en 67 / ja 61 / zh-Hans 52 /
  zh-Hant 49 of 80)
- `python tools/verify/l10n_check.py --strict-identical` → `164 translatable keys … 0 errors, 0 warnings`
- Extra: zh-Hans / zh-Hant listing blocks scanned with the checker's `PAIRS` (the checker only scans the policies):
  no wrong-script characters.
- Permissions are confirmed from `manifest-merger-debug-report.txt` (main checkout, built 09:54 after `8163e63`) and
  `gradlew :app:dependencies --configuration releaseRuntimeClasspath` in this worktree: INTERNET, ACCESS_NETWORK_STATE,
  AD_ID, ACCESS_ADSERVICES_AD_ID/ATTRIBUTION/TOPICS ← `play-services-ads-api` 24.9.0; WAKE_LOCK ←
  `play-services-measurement-sdk-api` 20.1.2 + `androidx.work` 2.7.0; FOREGROUND_SERVICE ← `androidx.work` 2.7.0. This
  matches the Lead's list. No Firebase in the classpath; only the measurement *API/base* artifacts that the ads SDK
  pulls in.

## Design system checklist (04 §8)
- n/a (no UI code). The string change is one sentence in the existing disclosure screen; FIX8-7 checks clipping.

## Localization checklist (05 §2-§4)
- Key changed (not added): `onb_a11y_not_stored` in all 5 locales; no placeholders, no plurals, no escapes needed (no
  apostrophe in en).
- Disclosure translated faithfully per 05 §4: both statements (never sent anywhere; internet only for ads on the
  app's own screens) in every locale; ko keeps the existing 합니다 style of this block.
- Glossary: policies use 신체 활동 권한 / 身体活动权限 / 體能活動權限, 无障碍服务 / 無障礙服務, 设置向导 / 設定精靈 (setup),
  统计 / 統計, 设置 / 設定; checker reports no variants and no wrong-script characters.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Runtime rows FIX8-1..FIX8-9 (device / release build / AdMob account). FA1 owns the matching TODO entries for its
  UI rows; the AdMob account + app-ads.txt TODO already exists (Lead, `CLAUDE_CODE_TODO.md` FIX8). I did not edit
  `CLAUDE_CODE_TODO.md` (not in FA2's ownership), so no duplicate entry.
- `<VERIFY>` items:
  1. Google's disclosure page covers SDK **25.5.0**; we ship **24.9.0**. Confirm that 24.9.0 collects nothing more,
     or re-check after the 25.x upgrade.
  2. Google publishes no data disclosure for **UMP**. Confirm UMP adds no data type.
  3. Data safety Console label mapping, "ephemeral", "required", and the deletion-request answer (No).
  4. The Play Console "Advertising ID" declaration wording. The fetched Advertising ID help page does not describe
     the form.
  5. Target audience "13+": Play has no single 13+ option, and "13-15 may be considered to include children in some
     locales". If the Console then asks for Families obligations, drop 13-15 (Lead decision).
  6. The US state regulations message and the EEA message depend on what is published in AdMob Privacy & messaging.
     The US "sale/sharing" wording also needs confirming.
  7. AdMob report contents ("aggregated reports only").
  8. Privacy options label = FA1's `settings_privacy_options` (read-only peek at FA1's worktree: "Privacy options",
     "개인정보 보호 옵션", "プライバシー オプション", "隐私选项", "隱私權選項"). Re-check after the FA1 merge.
  9. GitHub Pages: a project site cannot serve `/app-ads.txt` at the host root.
  10. Screenshot rules for ads.
  11. Whether IARC has its own ads question.
  12. Release build with the real IDs before upload.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- Written directly (FA2 owns the file): §v1.12 FIX8-1..FIX8-9. FIX8-1 and FIX8-6 are blocking; FIX8-8 must pass
  before any upload.

## Open questions / assumptions
- **Banner placement vs AdMob policy — closed (Lead, after review):** AdMob's "Discouraged banner implementations"
  (https://support.google.com/admob/answer/6275345) warns against banners "immediately next to … Navigational
  buttons … or a custom app menu bar". The app has no bottom tab bar (FA1: banner = Scaffold bottomBar of Home /
  Stats / Settings), so the concern reduces to spacing from the system navigation bar / gesture area;
  `closed_testing.md` §3 now says that, with an on-device `<VERIFY>`.
- Assumed the app's own network use = zero (L-AD5). The policies attribute all traffic to Google's SDKs.
- I did not hard-code the app-ads.txt TAG ID: Google's help page does not show it and says to copy the personalized
  snippet from AdMob, so the docs say exactly that.
- The ko policy stays the primary text; en/ja/zh are its translations with the same structure and `<VERIFY>` tags.

## Review minors (after PASS)
- `play_listing_draft.md` §5: the "solely responsible" sentence is no longer in quotation marks (paraphrased, cited
  [S7]); the ad-ID bullet explains that [S7]'s "optional" refers to the developer removing AD_ID from the manifest,
  not a user choice, so "Required" stays `<VERIFY>`.
- `closed_testing.md` §3: the ads-policy risk is reworded to spacing from the system navigation bar / gesture area
  (no bottom tab bar).

## blocked_by
- none

## contract_change_request
- none
