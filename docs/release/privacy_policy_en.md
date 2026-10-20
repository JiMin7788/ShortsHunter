# ShortsHunter Privacy Policy

> Draft, not legal advice. Fill every `<...>` placeholder and confirm it matches the shipped build before publishing.
> Google Play hosting rules: active, public, non-geofenced URL; not a PDF; not editable. The Korean version
> (`privacy_policy_ko.md`) is the primary text; this is a translation.

- App: ShortsHunter (package `com.shortshunter.app`)
- Developer: `<DEVELOPER_NAME>` (must match the name shown on the Play listing)
- Contact: `<CONTACT_EMAIL>`
- Effective date: `<EFFECTIVE_DATE>`

## 1. Summary

ShortsHunter **does not collect or transmit any personal data.** The app has no internet permission and uses no
analytics, advertising or remote servers. Everything below happens only on your device.

## 2. Information processed on your device

| Information | Purpose | Stored? | Sent off device? |
|---|---|---|---|
| Screen structure (accessibility service; only YouTube/Instagram screens are classified) | Decide whether the current screen is Shorts/Reels | No — discarded right after classification | No |
| Step-detector events (step sensor, physical-activity permission) | Count the steps needed to stop the siren | No — only the in-progress count is kept in memory | No |
| App settings (vibration count, wait time, volume, steps, sleep window, …) | Behave as configured | Yes, app-private local storage | No |
| Emergency-unlock log (timestamps) | 3-per-day limit and strict mode | Yes, app-private local storage | No |
| Call state / screen-off state | Stop the alert immediately during calls or when the screen turns off | No | No |

- The accessibility service only **reads** the screen. It never operates other apps (no taps, gestures or global
  actions such as Back).
- Screen content of apps other than YouTube/Instagram is not classified; switching to another app is only used as
  the signal "left Shorts".
- App data is excluded from device backup.
- The distributed app has no feature that records screen content.

## 3. Sharing with third parties

None. No information is shared with or sold to anyone.

## 4. Retention and deletion

- Settings and the emergency log are deleted immediately when you uninstall the app or use
  Settings > Apps > ShortsHunter > Storage > Clear data.
- The developer has no access to your data, so no deletion request process is needed.

## 5. Permissions

| Permission | Why |
|---|---|
| Accessibility service | Detect Shorts/Reels screens; show the warning overlay |
| Physical activity (`ACTIVITY_RECOGNITION`) | Stop the siren by walking |
| Vibrate (`VIBRATE`) | Warning vibration |

No internet permission is requested. You can revoke permissions at any time in system settings; only the related
feature stops working.

## 6. Children

The app is not directed at children and collects no data from anyone, including children.

## 7. Changes

Changes will be posted on this page with a new effective date.

## 8. Contact

`<CONTACT_EMAIL>`
