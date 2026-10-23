# ShortsHunter Privacy Policy

> Draft, not legal advice. Fill every `<...>` placeholder and confirm it matches the shipped builds before publishing.
> Google Play hosting rules: active, public, non-geofenced URL; not a PDF; not editable. The Korean version
> (`privacy_policy_ko.md`) is the primary text; the English, Japanese and Chinese versions are translations.

- App: ShortsHunter v1 — Android (package `com.shortshunter.app`) and iOS (bundle ID `com.shortshunter.app`)
- Developer: `<DEVELOPER_NAME>` (must match the name shown on the store listings)
- Contact: `<CONTACT_EMAIL>`
- Effective date: `<EFFECTIVE_DATE>`

## 1. Summary

- **Screen information, statistics and settings never leave your device.** ShortsHunter has no accounts, no
  analytics and no servers of its own, and its own code makes no network connections. Everything in §2 and §3
  happens only on your device and stays there.
- **Android: ads.** The Android app shows one banner ad from Google AdMob at the bottom of its own Home, Stats and
  Settings screens — never in the warning card or siren, never during setup and never over other apps. To show and
  measure these ads, Google's ad SDKs inside the Android app (Google Mobile Ads SDK and the User Messaging Platform
  consent SDK) collect some device data and send it to Google. §4 lists what, why, and your choices.
- **iOS: no ads.** The iOS app contains no ads and no network code and does not collect, transmit or share any data.

## 2. Android: information processed on your device

| Information | Purpose | Stored? | Sent off the device? |
|---|---|---|---|
| Screen structure of the YouTube and Instagram apps (accessibility service: the types and IDs of on-screen elements) | Decide whether the current screen is Shorts or Reels | No — discarded right after each check | No |
| Package names of the apps on screen (the app in front, split-screen and picture-in-picture windows) and of your current keyboard | TikTok-family apps (TikTok, TikTok Lite, Douyin, …) are recognized from the package name alone — their screen content is not read. Another app on screen (its picture-in-picture window included) is the signal that you "left the short-form video"; a Short moved to picture-in-picture still counts as watching until you close it. Keyboard and system windows are ignored. | No | No |
| Step-detector events (step sensor, Physical activity permission) | Count the steps that stop the siren | Only the number of steps walked during sirens, added to today's statistics (below) | No |
| App settings (apps to detect, daily free time, vibration, wait time, siren volume, steps to unlock, Sleep mode, …), plus two technical values: the alarm volume to restore after a siren and when the last unlock re-arm started (each deleted once used) | Behave as you configured | Yes, in app-private storage | No |
| Emergency-unlock log (date and time of each use) | 3-per-day limit, 30-minute strict mode, list of the last 30 days in Settings | Yes, in app-private storage; entries older than 30 days are deleted | No |
| Daily statistics: for each local date, the number of short-form sessions, times resisted, sirens, steps walked, emergency unlocks, and the watch time; plus three numbers for streaks (first day of use, last day with a siren or emergency unlock, best streak) | Stats screen, Home "Today", streaks, and the daily free time (today's watch time) | Yes, in app-private storage; days older than 90 days are deleted automatically | No |
| Call state and screen on/off | Stop the alert immediately during calls or when the screen turns off | No | No |

- Statistics contain only numbers and dates. They never contain app names, package names, video titles or anything
  shown on the screen.
- Daily free time adds no new data: the remaining free time is today's allowance minus today's watch time.
- The accessibility service only **reads**. It never operates other apps (no taps, gestures, or global actions such
  as Back).
- App data is excluded from Android cloud backup and device-to-device transfer.
- Builds distributed through the store have no feature that records screen content (a screen-structure dump exists
  only in developer builds).
- None of the information in this table is ever given to the ad SDKs or to Google (§4).

## 3. iOS: information processed on your device

iOS does not let apps read other apps' screens. The iOS version therefore works at the app level with Apple's
Screen Time API (Family Controls, Device Activity, Managed Settings).

| Information | Purpose | Stored? | Sent off the device? |
|---|---|---|---|
| The apps (or categories / websites) you pick in Apple's picker | Which apps get daily free time and the shield (siren card) | Yes, as opaque tokens from Apple in the app's shared on-device container. The app cannot see their names, and cannot see what you watch or do inside them. | No |
| Screen Time threshold events (iOS tells the app when your daily free time on the picked apps is about to run out and when it has run out) | Warning notification, shield, siren | Only the current lock state | No |
| Step count (Motion & Fitness, pedometer) while the walking screen is open | Count the steps that lift the shield | Only the steps walked, added to today's statistics, and the progress of the current walk | No |
| Settings, emergency-unlock log, daily statistics (for each local date: limits reached, times resisted, sirens, steps walked, emergency unlocks — no watch time) and three streak numbers (first day, last day with a siren or emergency unlock, best streak) | Behave as configured; 3-per-day limit and strict mode; Stats screen and streaks | Yes, on the device; emergency log 30 days, statistics 90 days | No |

- Notifications (warning, siren, bedtime) are scheduled locally on the device. There are no push notifications.
- Apple's Screen Time framework processes your app usage on the device under Apple's own privacy terms; ShortsHunter
  only receives the events listed above.
- Like other app data, this data can be part of your own encrypted iPhone backup (iCloud or computer). The developer
  has no access to it.

## 4. Android: ads (Google AdMob) and sharing with third parties

The Android app shows an anchored banner ad at the bottom of its Home, Stats and Settings screens. Ads are provided by
Google through the Google Mobile Ads SDK; consent is handled by Google's User Messaging Platform (UMP) SDK. Ads are
limited to Google's "PG" maximum ad content rating. The iOS app has no ads.

**What Google's ad SDK collects and sends to Google.** According to Google's disclosure for the Google Mobile Ads
SDK [G1], the SDK automatically collects and shares with Google:

| Data | What it is (per Google [G1]) |
|---|---|
| IP address | Your device's IP address, which may be used to estimate the general (approximate) location of the device |
| Product interactions | Product interactions and interaction information, including app launch, taps and video views |
| Diagnostic information | Performance of the app and the SDK, e.g. app launch time, hang rate, energy usage |
| Device and account identifiers | Android advertising ID, app set ID and, if applicable, other identifiers related to signed-in accounts on the device |

- **Purposes** (per Google [G1]): advertising (showing ads, and personalized ads where you have agreed or where the
  law allows), analytics (ad measurement), and fraud prevention.
- **Security:** Google states that this data is encrypted in transit (TLS) [G1].
- **How Google uses it:** Google's explanation "How Google uses information from sites or apps that use our services"
  [G2] and Google's Privacy Policy [G3]. Google processes this data under its own policies; the developer has no
  access to it beyond the aggregated reports AdMob provides `<VERIFY: AdMob reporting contents>`.
- **What is never given to Google or the ad SDK:** the screen information read by the accessibility service, the
  names of apps on screen, your statistics, settings and emergency-unlock log. Ad requests carry no keywords, content
  URL or custom targeting from ShortsHunter. No ad code runs in the accessibility service.
- **Your choices:**
  - **Consent (EEA, UK, Switzerland):** before any ad is requested, Google's consent form asks for your choices.
  - **US states with privacy laws:** Google's US state regulations message lets you opt out of the use of your data
    for personalized ads `<VERIFY: depends on the messages published in AdMob Privacy & messaging>`.
  - You can change these choices at any time in ShortsHunter **Settings > Privacy options** (shown when this applies
    in your region) `<VERIFY: label = FA1 settings_privacy_options>`.
  - **Advertising ID:** reset or delete it in your Android settings (for example Settings > Privacy > Ads, or
    Settings > Google > Ads; the path varies by device).
- Apart from the data Google's ad SDKs send to Google as described here, no information is shared with or sold to
  anyone. Some US state laws may treat sending data to Google for personalized ads as "selling" or "sharing"; the
  choices above cover that `<VERIFY>`.

## 5. Retention and deletion

- Daily statistics are kept for 90 days and then deleted automatically; the emergency-unlock log keeps 30 days.
  Settings and the three streak numbers are kept until you delete the app's data.
- Uninstalling the app (or, on Android, Settings > Apps > ShortsHunter > Storage > Clear data) deletes everything
  immediately.
- No copy of this on-device data exists anywhere else and the developer has no access to it, so there is nothing to
  request.
- Android ads: data collected by Google's ad SDKs (§4) is kept and deleted by Google under its Privacy Policy [G3];
  the developer cannot view or delete it. You can reset or delete your advertising ID in Android settings at any time.

## 6. Permissions

| Platform | Permission | Why |
|---|---|---|
| Android | Accessibility service | Detect Shorts/Reels screens and which apps are on screen; show the warning overlay |
| Android | Physical activity (`ACTIVITY_RECOGNITION`) | Stop the siren by walking |
| Android | Vibrate (`VIBRATE`) | Warning vibration |
| Android | Internet, network state (`INTERNET`, `ACCESS_NETWORK_STATE`) — added by the Google Mobile Ads SDK | Load banner ads and the consent form (§4); not used by ShortsHunter's own code |
| Android | Advertising ID (`com.google.android.gms.permission.AD_ID`, `ACCESS_ADSERVICES_AD_ID`, `ACCESS_ADSERVICES_ATTRIBUTION`, `ACCESS_ADSERVICES_TOPICS`) — added by the Google Mobile Ads SDK | Advertising ID and Android's privacy-preserving ad APIs, for ads only (§4) |
| Android | Wake lock, foreground service (`WAKE_LOCK`, `FOREGROUND_SERVICE`) — added by libraries the ad SDK uses (WorkManager, Google Play services measurement API) | Background tasks of those libraries; no user data of ShortsHunter's own |
| iOS | Screen Time (Family Controls, for your own iPhone) | Daily free time and the shield on the apps you pick |
| iOS | Motion & Fitness | Lift the shield by walking |
| iOS | Notifications | Warning, siren and bedtime notifications |

The internet permissions are used only by Google's ad SDKs (§4). The iOS app requests no network access. You can
revoke the runtime permissions (accessibility service, Physical activity, Motion & Fitness, Screen Time,
notifications) at any time in the system settings; only the related feature stops working.

## 7. Children

The app is not directed at children (Google Play target audience: 13 and over `<VERIFY: final age groups>`). It
does not knowingly collect data from children. The app's own features collect no data from anyone; on Android,
Google's ad SDKs collect the data in §4, with ads limited to the "PG" content rating.

## 8. Changes

Changes will be posted on this page with a new effective date.

## 9. Contact

`<CONTACT_EMAIL>`

## Sources (accessed 2026-10-23)

- [G1] Google Mobile Ads SDK — Google Play data disclosure:
  https://developers.google.com/admob/android/privacy/play-data-disclosure (page "last updated 2026-10-22", written
  for SDK 25.5.0; the app ships 24.9.0 `<VERIFY>`)
- [G2] How Google uses information from sites or apps that use our services:
  https://policies.google.com/technologies/partner-sites
- [G3] Google Privacy Policy: https://policies.google.com/privacy
