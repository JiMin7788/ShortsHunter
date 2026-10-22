# ShortsHunter Privacy Policy

> Draft, not legal advice. Fill every `<...>` placeholder and confirm it matches the shipped builds before publishing.
> Google Play hosting rules: active, public, non-geofenced URL; not a PDF; not editable. The Korean version
> (`privacy_policy_ko.md`) is the primary text; the English, Japanese and Chinese versions are translations.

- App: ShortsHunter v1 — Android (package `com.shortshunter.app`) and iOS (bundle ID `com.shortshunter.app`)
- Developer: `<DEVELOPER_NAME>` (must match the name shown on the store listings)
- Contact: `<CONTACT_EMAIL>`
- Effective date: `<EFFECTIVE_DATE>`

## 1. Summary

ShortsHunter **does not collect, transmit or share any personal data.** There are no accounts, no analytics, no
advertising and no servers. The Android app has no internet permission; the iOS app contains no network code.
Everything described below happens only on your device and stays there.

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

## 4. Sharing with third parties

None. No information is shared with or sold to anyone.

## 5. Retention and deletion

- Daily statistics are kept for 90 days and then deleted automatically; the emergency-unlock log keeps 30 days.
  Settings and the three streak numbers are kept until you delete the app's data.
- Uninstalling the app (or, on Android, Settings > Apps > ShortsHunter > Storage > Clear data) deletes everything
  immediately.
- No copy exists anywhere else and the developer has no access to your data, so there is nothing to request.

## 6. Permissions

| Platform | Permission | Why |
|---|---|---|
| Android | Accessibility service | Detect Shorts/Reels screens and which apps are on screen; show the warning overlay |
| Android | Physical activity (`ACTIVITY_RECOGNITION`) | Stop the siren by walking |
| Android | Vibrate (`VIBRATE`) | Warning vibration |
| iOS | Screen Time (Family Controls, for your own iPhone) | Daily free time and the shield on the apps you pick |
| iOS | Motion & Fitness | Lift the shield by walking |
| iOS | Notifications | Warning, siren and bedtime notifications |

No internet permission is requested. You can revoke any permission at any time in the system settings; only the
related feature stops working.

## 7. Children

The app is not directed at children and collects no data from anyone, including children.

## 8. Changes

Changes will be posted on this page with a new effective date.

## 9. Contact

`<CONTACT_EMAIL>`
