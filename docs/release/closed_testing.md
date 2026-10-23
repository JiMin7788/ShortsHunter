# Developer account + closed testing (stage 6)

Current Google Play requirements, looked up 2026-10-21 (sources at the bottom); FIX8 ads items (AdMob, app-ads.txt,
consent messages) looked up 2026-10-23. Rules change; re-check the linked pages right before acting. Not legal advice.

## 1. Requirements summary (as of 2026-10-21)

| Topic | Current rule | Source |
|---|---|---|
| Who must run a closed test before production | **Personal** developer accounts created after **2023-11-13** | [S1] |
| Testers | At least **12** testers opted in to a closed test | [S1] |
| Duration | Those testers opted in **continuously for ≥ 14 days** (opt-out → 14-day count restarts for that tester) | [S1] |
| Production access | Dashboard → "Apply for production" → 3-part questionnaire (closed test, app, production readiness); review typically ≤ 7 days, may require more testing | [S1] |
| Device verification | New personal accounts must verify access to a physical, non-rooted Android 10+ phone via the Play Console mobile app | [S2] |
| Accessibility API | Non-tool apps: in-app prominent disclosure + consent, Play Console declaration **with video**; applies to closed tracks too since the app is "published" there | [S3] |
| Data safety + privacy policy | Form required even if no data collected; privacy policy URL mandatory for all apps | [S4][S5] |
| Health apps declaration | Required for every app on any track incl. closed testing (answer "no health features" if so) | [S6] |
| Ads (FIX8, D16) | Declare "contains ads" (banner ads from a third-party SDK count); the listing shows a "Contains ads" label | [S9] |
| app-ads.txt | File at the root of the developer website linked in the Play listing; AdMob crawls `https://<host>/app-ads.txt` (up to one subdomain level, `www.`/`m.` excluded); changes can take up to 24 h | [S10] |
| Consent messages | EEA/UK/CH "European regulations" message and "US state regulations" message are created and published in AdMob > Privacy & messaging; the app gathers consent with the UMP SDK | [S11][S12] |
| Android developer verification (outside Play) | Phased: limited-distribution (hobbyist, ≤ 20 devices, no fee/ID) accounts since 2026-08; enforcement in BR/ID/SG/TH from 2026-09-30; global 2027+. Play apps are registered automatically for most cases. Relevant only if sideloading builds to testers later | [S7] |

The rule is scoped to personal accounts [S1]; organization accounts have different (unverified here) registration
requirements. For a solo developer the personal account path is assumed.

## 2. Step-by-step

### A. Before the account
1. Finish stage 5 (`runtime_test_plan.md` pass criteria) — the closed test should be a polish phase, not debugging.
2. Confirm the release build has no dump toggle and writes no dump files (D7; `runtime_test_plan.md` B7).
3. Host `privacy_policy_ko.md` (+ `_en`, `_ja`, `_zh-Hans`, `_zh-Hant`) at a public, non-PDF URL → `<PRIVACY_POLICY_URL>`.
   Use a site whose **root** you control (it also serves `app-ads.txt`, step A6), e.g. a GitHub Pages *user* site
   `<user>.github.io` or your own domain — a project site (`<user>.github.io/<repo>/`) cannot put a file at the
   host root `<VERIFY>`. That site's URL is the developer website `<DEVELOPER_WEBSITE_URL>`.
4. Prepare `<CONTACT_EMAIL>` (shown publicly on the listing).
5. **AdMob account (FIX8, Lead/human):** create the AdMob account with the same Google account, add the Android app
   (link it to the Play listing once published), create one **banner** ad unit, and write the IDs to the repo-root
   `admob.properties` (`appId=ca-app-pub-…~…`, `bannerId=ca-app-pub-…/…`; committed, the IDs are not secret; L-AD6,
   `CLAUDE_CODE_TODO.md` FIX8). Without the file the release build falls back to Google's test IDs — never publish
   that build `<VERIFY: build with real IDs before upload>`. In AdMob > Privacy & messaging, create and **publish** the European regulations message (EEA, UK,
   Switzerland) and the US state regulations message [S11][S12].
6. **app-ads.txt:** copy the personalized line from AdMob (Apps > View all apps > app-ads.txt > How to set up
   app-ads.txt; format `google.com, pub-<PUBLISHER_ID>, DIRECT, <id from the AdMob snippet>`) into `app-ads.txt` at
   the root of `<DEVELOPER_WEBSITE_URL>` (same static site as the privacy policy). Enter that site as "Developer
   website" in Play Console (Store presence > Store settings > Store listing contact details) — AdMob finds the file
   through it [S10]. Check AdMob's app-ads.txt status after ≤ 24 h.

### B. Developer account
1. Create a Play Console account as **Personal**; pay the registration fee `<CHECK current fee in Console>`.
2. Complete identity + contact verification as prompted (legal name must match ID).
3. Install the Play Console app on a real Android 10+ phone and complete **device verification**. [S2]

### C. App setup
1. Create app "ShortsHunter", default language Korean (ko-KR), App, Free. Add listing translations en-US, ja-JP,
   zh-CN, zh-TW (copy in `play_listing_draft.md` §1).
2. Upload signed AAB (Play App Signing), built with the real AdMob IDs (A5). Confirm the merged manifest has exactly
   the permissions listed in `play_listing_draft.md` §5 "Re-check before each release" (INTERNET, network state,
   AD_ID and ADSERVICES come only from the ads SDK; P1 as revised by D16). Our own code makes no network calls.
3. App content: privacy policy, **ads = Yes** [S9], **advertising ID = Yes** (`play_listing_draft.md` §6), app
   access notes, content rating (IARC), target audience **13 and over** (§4 there), data safety (§5 there: ad SDK
   data declared), health apps declaration, **Accessibility API declaration + video** (`accessibility_declaration.md`,
   resubmitted for FIX8).
4. Store listing from `play_listing_draft.md` §1, one per locale (icon 512×512, feature graphic 1024×500, ≥ 2 phone
   screenshots per locale).

### D. Closed test (≥ 12 testers × 14 days) [S1][S8]
1. Test and release → Testing → Closed testing → create track (e.g. `closed-alpha`).
2. Testers: create an email list (or a Google Group `<group>@googlegroups.com`). Recruit **15–20** people to keep
   ≥ 12 even if a few opt out. Testers need a Google account; Galaxy users preferred (target device).
3. Release the AAB to the track; send it for review. After status is "Published", copy the **opt-in link** and
   share it. Each tester must open the link, accept, and install from Play.
4. Ask testers to keep the app installed and opted in for the full 14 days and to actually use the core feature
   (Accessibility on, trigger a Shorts alert at least once, walk to unlock).
5. Collect feedback (feedback email/URL in the track, plus a simple form). Log issues; ship fixes as new closed
   releases — new builds do not reset the 14-day count as long as testers stay opted in. `<VERIFY>`
6. Track: start date `<DATE>`, opted-in count each few days `<n>`, earliest eligible date = start + 14 days.

### E. Apply for production [S1]
1. Dashboard → Apply for production. Prepare answers:
   - Recruiting testers: how hard, who (friends / unit colleagues `<...>`).
   - Feature coverage: did testers use detection, siren, step unlock, emergency unlock, sleep window.
   - Feedback summary + how collected; changes made because of it.
   - Target audience, value proposition (siren-not-block digital wellbeing), first-year installs estimate.
   - Why it is production-ready (runtime plan results, crash-free closed test).
2. Wait for review (≤ ~7 days). If more testing is requested, keep the closed test running.

## 3. Risks specific to ShortsHunter

- **Accessibility review rejection** is the main risk. Mitigations: narrow scope (YouTube Shorts, Instagram Reels,
  TikTok family by package name only), no actions on other apps, screen information never sent anywhere (the only
  network use is the AdMob banner on the app's own screens, no ad code in the service), clear video, disclosure
  exactly matching behaviour (resubmit the declaration + video for v1, which adds TikTok, and for FIX8, which adds ads).
- **Ads policy** — AdMob "discourages" banners placed right next to navigation buttons (accidental clicks) and
  forbids ads overlapping app content [S13]. The app has no bottom tab bar: the banner is the Scaffold bottom bar of
  Home / Stats / Settings, so the only nearby navigation is the system navigation bar / gesture area
  `<VERIFY on device: the banner sits above the navigationBars inset with clear spacing from the system buttons /
  gesture handle>`. Test ads only during development (debug = Google test IDs, D16); never click your own live ads.
- **Trademark/impersonation** — no YouTube/Instagram/TikTok logos in icon/screenshots; non-affiliation line.
- **Loud siren** — listing and onboarding state it is loud; P4 ensures it stops on calls/screen-off.
- **Tester attrition** — 12 is a minimum; recruit buffer.

## Sources (all accessed 2026-10-21)

- [S1] App testing requirements for new personal developer accounts — https://support.google.com/googleplay/android-developer/answer/14151465?hl=en
- [S2] Device verification for new personal developer accounts — https://support.google.com/googleplay/android-developer/answer/14316361?hl=en
- [S3] Use of the AccessibilityService API — https://support.google.com/googleplay/android-developer/answer/10964491?hl=en
- [S4] Data safety section — https://support.google.com/googleplay/android-developer/answer/10787469?hl=en
- [S5] User Data policy — https://support.google.com/googleplay/android-developer/answer/10144311?hl=en
- [S6] Health apps declaration form — https://support.google.com/googleplay/android-developer/answer/14738291
- [S7] Android developer verification — https://developer.android.com/developer-verification
- [S8] Set up an open, closed, or internal test — https://support.google.com/googleplay/android-developer/answer/9845334?hl=en

FIX8 sources (accessed 2026-10-23):
- [S9] Prepare your app for review (App content > Ads) — https://support.google.com/googleplay/android-developer/answer/9859455
- [S10] Set up an app-ads.txt file for your app (AdMob) — https://support.google.com/admob/answer/9363762
- [S11] Create a European regulations message for apps (AdMob) — https://support.google.com/admob/answer/10113207
- [S12] About US state regulations messages (AdMob) — https://support.google.com/admob/answer/10862202
- [S13] Discouraged banner implementations (AdMob) — https://support.google.com/admob/answer/6275345
