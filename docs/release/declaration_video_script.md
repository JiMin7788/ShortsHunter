# Accessibility declaration video — recording script (v1 + FIX8)

Scene-by-scene script for the video linked in the Play Console Accessibility API declaration
(`accessibility_declaration.md` §3 "Video link", shot list §5 — this script expands that list; if they differ, §5
wins). Target length 1:45–2:30, one continuous screen recording per scene, captions added while editing.
UI labels below are the English strings verbatim (`res/values/`).

## 1. Before recording

| Item | Setting | Why |
|---|---|---|
| Device | A real phone with a step sensor, YouTube, Instagram and TikTok installed and signed in | Emulators have no step detector (no siren scene) and cannot run real YouTube Shorts |
| Build | The **signed release** APK/AAB build (`./gradlew assembleRelease`) | The debug build adds the debug-dump line to the disclosure; the reviewer must see the release text |
| Fresh install | Uninstall ShortsHunter first (**wipes its stats and settings on that phone** — use a spare phone or accept the loss) | Scene 1 must start from the launcher with no prior consent |
| App language | English (system language, or Settings → Language after scene 4) | Reviewers read English; Korean captions are added as a second line |
| Time | Record outside 23:00–07:00, or the warning becomes the Sleep card | Sleep mode is on by default (23:00–07:00) |
| Picture-in-picture | YouTube must move Shorts to PiP on Home (e.g. YouTube Premium) — needed for scene 8 | If PiP is not available, drop scene 8 and say so in the reviewer notes |
| Ads | Release without `admob.properties` shows Google's **test** banner ("Test Ad"); with real IDs a live ad | Either is fine; never tap a live ad |
| Recorder | Android screen recorder with **device audio** (siren must be audible); Do Not Disturb on, notifications hidden | Personal notifications must not appear in the video |
| Volume | Media volume ~50 %; the siren is alarm-loud | — |

## 2. Scenes

| # | Time | What to do on screen | Caption (EN) | Caption (KO) |
|---|---|---|---|---|
| 1 | 0:00 | Home screen → tap the ShortsHunter icon. "Welcome to ShortsHunter" → **Next** | ShortsHunter warns you when you watch short-form videos. | 숏폼을 보면 경고해 주는 앱입니다. |
| 2 | 0:08 | "About accessibility access": hold 2 s, then scroll **slowly** to the bottom so every line is readable (reads / why / not stored or sent / no actions / other apps / consent hint) | This is the in-app disclosure shown before any accessibility access. | 접근성 권한을 켜기 전에 앱 안에서 보여 주는 고지입니다. |
| 3 | 0:25 | **Non-consent path:** do not tap the button. Show that **Next** is disabled and "Turn on the accessibility service to continue." is shown; tap **Back** | Without consent, detection stays off and setup cannot continue. | 동의하지 않으면 감지는 꺼진 채로 다음 단계로 갈 수 없습니다. |
| 4 | 0:33 | Tap **Agree and open settings** → system Accessibility settings → "ShortsHunter Detection" → turn on → confirm the system dialog → back to the app: status "On" → **Next** through physical activity (Grant permission → Allow) and battery (skip is fine) → **Get started** | Consent: the user turns the service on in system settings. | 동의하면 사용자가 시스템 설정에서 직접 서비스를 켭니다. |
| 5 | 0:55 | Settings → Unlock → **Steps to unlock** = 10 (minimum; default 100). Leave **Wait before the siren** at 3 seconds and Daily free time off (defaults) | A lower step count only to keep this video brief. | 영상 길이를 줄이려고 걸음 수를 낮췄습니다. |
| 6 | 1:05 | Open YouTube → Shorts. Vibration + "Caught you watching Shorts!" card → after the wait the siren and "🚨 Shorts alert 🚨" with the step count → walk until it reaches 0 → the siren stops | Accessibility is used only to recognise the Shorts screen; no actions are performed. | 접근성은 쇼츠 화면을 알아보는 데만 쓰며 다른 앱을 조작하지 않습니다. |
| 7 | 1:25 | Open TikTok → the same warning card appears → close TikTok (Home) → the warning stops | For TikTok and other apps only which apps are on screen is used; their screen content is not read. | TikTok 등은 어떤 앱이 화면에 있는지만 쓰고 화면 내용은 읽지 않습니다. |
| 8 | 1:35 | YouTube Short → warning → press Home: the Short continues in picture-in-picture and the warning stays → close the PiP window → the warning stops | A Short in picture-in-picture is still being watched; closing it counts as leaving. | PIP로 계속 재생되면 시청 중으로 보고, 닫으면 벗어난 것으로 봅니다. |
| 9 | 1:47 | Play a regular (long) YouTube video, then scroll the Instagram home feed → **no** warning | Regular videos and feeds are not affected. | 일반 동영상과 피드에는 반응하지 않습니다. |
| 10 | 1:57 | ShortsHunter → Settings → **What to detect**: show the three toggles (YouTube Shorts, Instagram Reels, TikTok) | The user chooses which apps are checked. | 감지할 앱은 사용자가 고릅니다. |
| 11 | 2:05 | Show the banner at the bottom of Home, Stats and Settings; recall that the warning card and siren (scenes 6–8) had none | Ads appear only on ShortsHunter's own screens; no accessibility data is used for ads. | 광고는 앱 자체 화면에만 나오며 접근성 데이터는 광고에 쓰지 않습니다. |
| 12 | 2:15 | Settings → About → **Run setup again** → the disclosure screen is shown again | The disclosure can be reviewed at any time. | 고지 화면은 언제든 다시 볼 수 있습니다. |

## 3. Editing and upload

- Captions: white text on a dark bar at the top of the frame (the bottom holds the banner and system bar);
  EN on line 1, KO on line 2. Cut dead time (walking can be sped up 4×, keep the step count visible). No music.
- Blur anything personal that slipped in (account avatar, notification, other people's videos' channel names if
  required by the recording region's rules).
- Export 1080p MP4. Upload to YouTube as **Unlisted** (not Private — the reviewer must open it without an
  invite). Title: "ShortsHunter — Accessibility API use (Play review)".
- Paste the URL into Play Console → App content → Accessibility API → video link, and record it in
  `accessibility_declaration.md` §3 (`<VIDEO_URL>`).
- Re-record when the API use changes (new target apps, new data, network use) — §3 of the declaration.
