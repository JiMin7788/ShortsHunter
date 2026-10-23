# Runtime test plan (stage 5, manual, human-gated)

Executed by the human on their own phone (primary: Samsung Galaxy, One UI). Results go in the tables
(`Result` = PASS / FAIL / note). Rules: `docs/00_PROJECT_OVERVIEW.md` (P1-P4, E1-E6, D1-D16).
§0-§6 = MVP plan (stage 5). **§v1** (end of file) = every runtime-only check added by the v1 modules M12-M18 and the
iOS app; run it on top of §0-§6 for a v1 release.

## 0. Setup

- Build: `<BUILD / versionCode>` · Device: `<MODEL, Android ver, One UI ver>` · YouTube `<ver>` · Instagram `<ver>`
- Defaults unless a test says otherwise: vibration 3, wait 3 s, steps 100 (use **10** for faster runs; record it),
  sleep window 23:00–07:00 (move it away from the test time), both apps enabled, `stopSirenOnExit = false`.
- Pre-req: M02 markers confirmed from real dumps (PROVISIONAL removed). If not, run §1 anyway and attach dumps for
  every FAIL.
- Volume: siren uses `STREAM_ALARM` — note the alarm volume before and after each siren test (D6 restore).

## 1. False-positive / false-negative matrix

"Expected" = should the alert flow start? Hold each screen ≥ 10 s. For "Yes" rows, also leave within 3 s once to
confirm cancel.

### YouTube

| # | Screen | Expected | Result |
|---|---|---|---|
| Y1 | Home feed (scrolling) | No | |
| Y2 | Home feed with a Shorts shelf visible (do not open) | No | |
| Y3 | Search results incl. Shorts thumbnails | No | |
| Y4 | Regular (long-form) video, portrait | No | |
| Y5 | Regular video, landscape full screen | No | |
| Y6 | Shorts tab (bottom nav) | **Yes** | |
| Y7 | Short opened from home-feed shelf | **Yes** | |
| Y8 | Short opened from search / channel page | **Yes** | |
| Y9 | Shorts comments sheet open over a Short | **Yes** (still Shorts) `<CONFIRM intended>` | |
| Y10 | Regular video comments sheet | No | |
| Y11 | PiP of regular video while on launcher | No | |
| Y12 | Swipe through 5 Shorts quickly | single continuous alert, no restart flicker | |
| Y13 | Subscriptions / Library / Settings | No | |

### Instagram

| # | Screen | Expected | Result |
|---|---|---|---|
| I1 | Home feed (photos + inline videos) | No | |
| I2 | Reel appearing inline in home feed `<CONFIRM intended: likely No>` | | |
| I3 | Stories | No | |
| I4 | Reels tab | **Yes** | |
| I5 | Reel opened from a DM | **Yes** | |
| I6 | Explore grid | No | |
| I7 | Reel opened from Explore | **Yes** | |
| I8 | DMs / profile / camera | No | |

### Other apps (E5)

| # | Screen | Expected | Result |
|---|---|---|---|
| O1 | Launcher, Chrome (incl. youtube.com/shorts in browser), KakaoTalk | No (browser and non-target apps are out of scope, E5) | |
| O1b | TikTok-family app (TikTok, TikTok Lite; Douyin if installed), TikTok toggle on (default) — any screen, incl. profile / search | **Yes**: the whole app is a target (D9); toggle off → No. Details: §v1 M14-5 / M16-6 | |
| O2 | Notification shade pulled down over a Short | alert continues; no "left Shorts" (arch §6.4) | |
| O3 | Recents screen from a Short | treated as leaving (`<CONFIRM>`) | |

## 2. Core flow + decisions

| # | Case | Expected | Result |
|---|---|---|---|
| F1 | Open Short, stay | 3 vibration pulses + "Caught you watching Shorts!" overlay (`overlay_warning_title`) → siren after 3 s | |
| F2 | Leave within 3 s | warning cleared, no siren | |
| F3 | Walk N steps during siren | siren stops; alarm volume restored (D6) | |
| F4 | D3: after step unlock, still on Short | warning restarts immediately | |
| F5 | D1: siren running, press Back to YouTube home | siren continues until steps walked | |
| F6 | `stopSirenOnExit = true`, leave Short | siren stops | |
| F7 | P4: during siren, tap outside the overlay card (e.g. status bar, other UI) | touches pass through | |
| F8 | Per-app toggle: disable Instagram, open Reels | No alert | |
| F9 | Settings change (wait 5 s) applies without restarting service | | |

## 3. Exceptions E1–E6

| # | Case | Expected | Result |
|---|---|---|---|
| E1a | Power button during warning | everything stops at once | |
| E1b | Power button during siren | siren stops, volume restored; screen back on over Short → flow restarts per rules | |
| E2a | Incoming call while siren plays | stops on ringing | |
| E2b | Watching a Short during a phone call (speaker) | no detection | |
| E2c | KakaoTalk / other VoIP call (`AudioManager.mode` ≠ NORMAL) | stops; no detection | |
| E2d | After call ends, still on Short | detection resumes | |
| E3 | Inside sleep window, open Short | vibration + overlay only, **no siren**; cleared on leaving | |
| E4a | Emergency unlock button on siren overlay | siren stops; count 1/3; timestamp logged | |
| E4b | Within 30 min after emergency → open Short | strict mode: siren immediately, no warning | |
| E4c | D3: after emergency unlock while still on Short | no re-arm until leaving Shorts | |
| E4d | 4th emergency in one day | button unavailable / refused | |
| E4e | Day rollover | count resets `<CONFIRM local midnight>` | |
| E6a | Revoke Physical activity permission, trigger siren | siren treated as unlocked + overlay hint; not counted as emergency | |
| E6b | Device without step detector (if available), Physical activity allowed | no siren, treated as an unlock (not an emergency); hint card body "This phone can't count steps. Warnings only." (`overlay_steps_no_sensor_body`); Home red card "Step sensor — Not available …" (`home_problem_sensor_*`), also on onboarding step 3: see §v1 FIX1-4 | |

## 4. Battery and background survival (Samsung)

| # | Check | Pass criterion | Result |
|---|---|---|---|
| B1 | 24 h normal use, service enabled. Settings > Battery (Device care) > usage per app | ShortsHunter ≤ `<2>` % of daily drain; no "consuming a lot of battery" warning | |
| B2 | Same as B1 but 2 h of YouTube use in the window | ShortsHunter share stays small vs YouTube `<record numbers>` | |
| B3 | Samsung battery optimization: app set to "Unrestricted" (via onboarding step 4) | after 24 h + overnight, detection still works without reopening the app | |
| B4 | App left at default ("Optimized") or put in "Sleeping/Deep sleeping apps" | record whether the accessibility service is killed; document required user setting | |
| B5 | Reboot phone | service re-enabled automatically by system; detection works | |
| B6 | Debug build, dump mode OFF: check app files dir | no dump files written (P2) | |
| B7 | **Release build** (D7): open Settings, then visit Shorts and Reels several times | no developer/debug dump switch in Settings; no dump files in the app files dir; no dump output in `adb logcat` | |

## 5. Known bypasses (accepted for MVP — record, don't fix)

| Bypass | Notes |
|---|---|
| Screen off (E1) | Intentional safety rule; turning screen off ends the siren |
| Revoke Physical activity permission (E6) | Siren counts as unlocked; tracked for stage 5 |
| Disable accessibility service | Detection stops; Home hero shows "Protection is off" (`home_hero_off_title`) |
| Force-stop / uninstall the app | Ends everything |
| Mute alarm volume during siren | Siren forces volume (D6) — verify it can't be lowered `<record behaviour>` |
| Phone call / fake VoIP mode (E2) | Safety rule |
| Watch via mobile browser / other short-form apps (Facebook Reels, Snapchat Spotlight, …) | Out of scope (E5). The TikTok family is a whole-app target since v1 (D9), not a bypass |
| Shake phone to fake steps | Possible with step detector; record if trivial |

## 6. Pass criteria (stage 5 exit)

- All "Yes" rows in §1 detected within ≤ 2 s of the screen appearing; **0 false positives** in "No" rows across two
  runs (or each documented with a dump and an accepted rule change).
- All §2 and §3 rows PASS (P4 rows E1/E2/F7 are blocking: any FAIL = no release).
- B1/B3/B5/B7 PASS; B4 behaviour documented in onboarding/listing.
- No crash or ANR during the whole plan (check `adb logcat` for `FATAL`/`ANR` if connected).
- Results committed to this file or a dated copy; fails logged in `CLAUDE_CODE_TODO.md`.

## v1. Runtime checks for v1 (M12-M18 + iOS)

Rows come from the "Runtime plan rows" of `docs/reports/M12..M17_report.md` (IDs kept), the M15 iOS report and
M18 (localization). The matching `CLAUDE_CODE_TODO.md` items ("Runtime checks (device, human-gated)" and
"iOS (Mac required)") hold the file paths and adb commands; tick both when a row passes.

### v1.0 Setup

- Android build `<BUILD / versionCode>` · Device A: Android 13+ (per-app language, themed icons, predictive back)
  `<MODEL / Android / One UI>` · Device B (if available): Android ≤ 12 (language row hidden, API 26-30 paths)
- Installed: YouTube `<ver>`, Instagram `<ver>`, at least one TikTok-family app `<TikTok / TikTok Lite ver>`,
  an app with floating windows (Messenger chat heads or Samsung Edge panel)
- Defaults unless a row says otherwise: vibration 3, wait 3 s, steps 100 (10 for faster runs; record it), free time
  Off, Sleep mode moved away from the test time, all three targets on, stop-on-exit off.
- iOS: Mac build + signing per `ios/README.md` and `CLAUDE_CODE_TODO.md` "iOS (Mac required)"; iPhone on iOS 17.4+
  `<MODEL / iOS ver>`.

### v1.1 Design system: overlay, theme, icon, preview (M12)

| # | Check | Expected | Result |
|---|---|---|---|
| M12-R1 | Trigger Warning, Siren (walk a few steps), Sleep, StepsUnavailableHint (deny Physical activity), AllowanceInfo (free time > 0); tap the side margins and the status bar while a card is up | Rounded card 12 dp from the sides, 8 dp below the status bar, shadow; amber / red↔dark-red every 500 ms / indigo / gray / teal; siren progress bar grows per step; emergency pill outlined white, 50 % alpha with "none left" at 0; hint + info auto-hide after 3 s. Taps in the margins / status bar reach the app below (P4, **blocking**) | |
| M12-R2 | Switch system dark mode; open the sleep-time picker | Window background `#121318` (dark) / `#FBF8FF` (light); Android 12+ splash on the background token with the adaptive icon; the picker is the Material 3 clock dialog in brand colors (indigo in light, light indigo in dark; details FIX2-7) | |
| M12-R3 | Home screen + app drawer in circle and rounded-square masks; Android 13+ themed icons on | Crosshair + play on indigo; themed icons use the monochrome layer | |
| M12-R4 | Settings → preview at 30 % and 100 % volume; double tap | Siren + vibration ≤ 3 s; alarm volume back to its previous value after auto-stop and after a manual stop; double tap restarts | |

### v1.2 Core logic v2: free time, vibration, TikTok, emergency, upgrade (M14)

| # | Check | Expected | Result |
|---|---|---|---|
| M14-1 | Daily free time 5 min → open Shorts; keep watching 5 min | Info card "5 min" ~3 s, no vibration; after 5 min vibration + warning → siren after the delay | |
| M14-2 | Leave Shorts while in free time; come back | Card gone, no alert later; on return the card shows the remaining minutes | |
| M14-3 | Inside the Sleep window with free time left; within 30 min after an emergency unlock with free time left | Sleep alert (vibration + sleep card), not the free-time card; after an emergency unlock the siren starts immediately despite free time | |
| M14-4 | Vibration 0 ("Off") | Warning card and siren with no vibration | |
| M14-5 | TikTok toggle on (default): open any TikTok-family screen; toggle off | On: the flow starts on any screen of the app (D9). Off: nothing happens | |
| M14-6 | Cold start straight into a siren; restart the app | Emergency button works once the log has loaded (normally < 1 s); the 3/day count is correct after a restart | |
| M14-7 | Install the MVP build, change settings, install v1 over it | Previous values kept, TikTok on, free time Off | |

### v1.3 Stats persistence (M13)

| # | Check | Expected | Result |
|---|---|---|---|
| M13-1 | Watch Shorts ~1 min, leave during a warning, wait > 2 s, force-stop, relaunch; then trigger a siren, wait > 2 s, force-stop, relaunch | Today's watch time / sessions / resisted unchanged, first day unchanged; after the siren: current streak 0, last unclean day = today, best streak unchanged | |
| M13-2 | Disable the accessibility service while on Shorts | Watch time up to that moment is kept | |
| M13-3 | During a 100-step siren, watch `files/datastore/stats.preferences_pb` | Rewritten at most once per 2 s (`adb shell run-as com.shortshunter.app ls -l --time-style=full-iso files/datastore/`) | |
| M13-4 | Watch across local midnight | Time split across the two day rows; the streak counts the new day | |

### v1.4 Integration v2: GoneFilter, free time, stats, TikTok, live status (M16)

| # | Check | Expected | Result |
|---|---|---|---|
| M16-1 | **Chat-head case:** start a warning on YouTube Shorts, then make a floating window of another app appear/update over it (Messenger chat head, Samsung Edge panel, floating video) | Warning keeps counting and the siren starts; no false "left Shorts" | |
| M16-2 | During a warning, swipe home or switch to another app; repeat ~0.2 s before the countdown ends; during a siren | Warning card disappears at once (at the latest after the ~0.3 s follow-up); no siren; a running siren continues (D1) | |
| M16-3 | During a warning: pull the notification shade / open the comment keyboard; open ShortsHunter (launcher / recents) | Shade / keyboard: warning continues. ShortsHunter: cancels at once | |
| M16-4 | Free time 1 min → open Shorts; leave after ~20 s; come back | Free-time card, no vibration; on return the card again, then vibration + warning ~40 s later, then the siren | |
| M16-5 | Walk off a siren; leave during a warning; disable the service while watching, relaunch | Sessions +1, sirens +1, steps walked = unlock steps, watch time grows; resisted +1; watch time kept after relaunch | |
| M16-6 | TikTok toggle on / off with a TikTok-family app; debug build with debug dump on | On: flow starts on any screen; off: nothing. No dump files for TikTok packages, YouTube/Instagram still dump | |
| M16-7 | During a siren open Home and Settings; walk it off / disable the service | Home shows steps left, preview disabled; back to idle afterwards | |
| M16-8 | Watch Shorts 3 min, then `adb shell am force-stop com.shortshunter.app` while Shorts is visible; relaunch | Today's watch time includes ≥ 2 min (≤ 60 s lost); used free time remembered; stats file rewritten about once per minute while watching | |

### v1.5 App UI v2: navigation, Home, Stats, Settings, onboarding (M17)

| # | Check | Expected | Result |
|---|---|---|---|
| M17-R1 | Home → Stats → back (button, system back, predictive back); same for Settings; dark mode; app language ko and en | Returns to Home; bars transparent, no content under them, icons readable in light and dark | |
| M17-R2 | Service off; on; TikTok off; all three off; siren running (stop-on-exit off) then open the app | Red "Protection is off" → tap opens Accessibility settings; "Protected — Watching Shorts, Reels, and TikTok"; list updates; "Nothing to watch" → tap opens Settings; "Siren on — N steps left" counting down, back to "Protected" after the last step | |
| M17-R3 | Deny Physical activity; leave battery optimized; fix both | Problem cards open App info / the battery list; cards gone after return | |
| M17-R4 | Watch ~1 min, leave during a warning, walk off a siren; free time 10 min; use an emergency unlock | Today tiles: watch time, 1 session, 1 resisted (green), steps; "Free time left" tile (hidden at Off); "1 / 3"; streak tile "🔥 N-day streak" | |
| M17-R5 | Stats on a fresh install; after use; TalkBack on the chart | Empty-state text + streak; 7 bars with narrow weekday labels ending today, today green with 0 sirens / indigo after a siren; TalkBack reads "Watch time, last 7 days: …" once; totals and current/best streak | |
| M17-R6 | Change every Settings control, kill the app, relaunch | Values kept; vibration and free time show "Off" at 0 | |
| M17-R7 | "Preview for 3 seconds" at 30 % / 100 %; Stop / back / home / screen off during it; open the app during a siren | Siren + vibration ≤ 3 s, label "Stop" while playing; sound stops at once; alarm volume restored; disabled with the caption during a siren | |
| M17-R8 | Android 13+: Language row → pick 한국어; Android ≤ 12 | "App language: System default (English)" opens the system per-app language screen; app in Korean, row "한국어"; no Language section on ≤ 12 | |
| M17-R9 | Emergency log after an unlock | Short localized style (en "10/21/26, 9:30 PM", ko "26. 10. 21. 오후 9:30") | |
| M17-R10 | **Onboarding TikTok disclosure:** fresh install; "Run setup again" | 5 steps with progress; step 2 covers TikTok and other apps ("only which apps are on screen (and whether one is in picture-in-picture)"); "Next" disabled until the service is on; status cards flip after returning from system settings; re-run ends on Home | |

### v1.6 Localization: ja, zh-Hans, zh-Hant (M18)

| # | Check | Expected | Result |
|---|---|---|---|
| M18-1 | Device A, per-app language 日本語 / 简体中文 / 繁體中文: walk through onboarding (5 steps), Home, Stats, Settings at default and largest font size | Every string translated (no English left except brand names), nothing clipped or overlapping; Settings language row shows 日本語 / 简体中文 / 繁體中文; with the app following the phone: "システムのデフォルト（日本語）" / "系统默认（简体中文）" / "系統預設（繁體中文）" | |
| M18-2 | Per locale: trigger every overlay card (Warning with wait 30 s, Siren with 1000 steps, emergency 3 left and none left, steps-unavailable, free time 120 min, Sleep) | Titles and bodies fully visible on the card (CJK ≤ 16 / ≤ 24 chars, longest listed in `M18_report.md`) | |
| M18-3 | App following the phone; set the phone language to zh-TW, zh-HK, zh-CN, zh-SG, ja-JP and an unsupported one (e.g. fr-FR) | zh-TW / zh-HK → Traditional; zh-CN / zh-SG → Simplified; ja-JP → Japanese; fr-FR → English | |
| M18-4 | Per locale: Home hero list, Stats chart (TalkBack), emergency log date, watch time ≥ 1 h | List joined by the locale (e.g. "ショート、リール、TikTok", "Shorts、Reels和TikTok（抖音）"); narrow weekday labels (月火… / 一二…); dates in the locale's short style; durations "1時間5分" / "1小时5分钟" / "1小時5分鐘" | |
| M18-5 | Per locale: onboarding step 2 and Android Accessibility settings → ShortsHunter | Disclosure text matches `accessibility_declaration.md` §4.3-§4.5; service label "ShortsHunter 検出" / "ShortsHunter 检测" / "ShortsHunter 偵測" with the translated description | |

### v1.7 iOS device checks (M15; Mac build required)

Build, signing, Family Controls entitlement and the device list: `CLAUDE_CODE_TODO.md` → "iOS (Mac required)".

| # | Check | Expected | Result |
|---|---|---|---|
| iOS-1 | Fresh install (iOS 17.4+) → onboarding; deny then approve Screen Time | Next disabled until approved | |
| iOS-2 | Free time 2 min, use a picked app | Warning ~1 min before; at 2 min siren notification + red siren card (shield) | |
| iOS-3 | Free time 0 after setup | Picked apps shielded immediately, no notification | |
| iOS-4 | Shield → "Walk to unlock" | App closes, notification; tap → walking screen, siren loops (also with the silent switch on) | |
| iOS-5 | Walk with the screen locked, then unlock | Counter catches up, no double count; at 0 the shield lifts; the walking screen says "You've got 10 min of use. Then the shield comes back." (`walk_done_body`) and Home "Unlocked: up to 10 min of use, then the shield returns" (`home_state_granted`) | |
| iOS-6 | After 30+ min of use today, walk off a shield and use the app | Grant lasts the full 10 minutes (no immediate re-shield); warning 1 min before its end, then shield | |
| iOS-7 | Incoming call / leave the walking screen / lock | Siren stops immediately; shield stays (P4, **blocking**) | |
| iOS-8 | Emergency unlock ×4 in one day | 1-3 lift the shield (history in Settings, last 30 days); button hidden after 3; shield again after 1 more minute of use within 30 min | |
| iOS-9 | Bedtime 23:00-07:00, reach free time at 23:30 | Only the "It's bedtime" notification, no shield | |
| iOS-10 | Midnight | Shields drop, full free time (pending change applied); stats roll; streak counts siren-free days | |
| iOS-11 | Free time 0, shielded, not unlocked today → set free time 20 | Shield lifts at once, 20 min armed; after any use/unlock a change shows "starts tomorrow" | |
| iOS-12 | Deny Motion & Fitness, get shielded | Red card on Home and Walk with Open Settings + emergency hint; no siren; shield stays | |
| iOS-13 | Corrupt / empty app selection while a shield is due | No shield claimed: Home "Protection is off", setup asks for apps | |
| iOS-14 | Languages ko / ja / zh-Hans / zh-Hant, dark mode | All screens, shield and notifications translated and readable; ja/zh wording matches Android for shared concepts (String Catalog aligned in M18 attempt 1b) | |

### v1.8 FIX1: fixes from FINAL_V1 attempt 1

Rows for the FIX1 changes (`docs/modules/FIX1_FINAL_V1.md`, verdict issues in brackets). Copy is checked by its string
key in all 5 locales.

| # | Check | Expected | Result |
|---|---|---|---|
| FIX1-1 | Screen lock set to **None**. Open YouTube Shorts and a TikTok-family app, press power (screen off) and leave the video playing so the app keeps changing its content; after a while turn the screen on | While the screen is off: no vibration, overlay or siren, even though the target app keeps sending content changes [A3]. After screen-on with Shorts visible, the normal flow starts | |
| FIX1-2 | Emergency unlock while still on Shorts → power off → power on → launcher or another app → open Shorts again: once inside the 30-min strict window, once after it | Inside the window: siren at once (strict). After it: normal warning → siren. A whole session never passes without an alert (L-A1) [A1] | |
| FIX1-3 | Note the alarm volume (e.g. 2/7). Start a siren, then `adb shell am force-stop com.shortshunter.app` (or App info → Force stop) while it sounds; re-enable the accessibility service (service path, FX1) and, separately, open the app from the launcher (MainActivity path, FX3). Repeat with the 3 s Settings preview and relaunching the app; repeat with preview and siren overlapping (multi-window) | Alarm volume back to the noted value as soon as the service connects or the app starts (`AlarmVolumeGuard.restorePending`); overlapping preview + siren also end at the noted value (L-A2) [A2, A8] | |
| FIX1-4 | Device without a step detector (emulator or a phone without `TYPE_STEP_DETECTOR`), Physical activity allowed or denied: open Home and onboarding step 3, then trigger a siren | Home shows a step-sensor problem card instead of a clean "Protected"; onboarding step 3 says this phone can't count steps; the hint card uses the no-sensor body (`overlay_steps_no_sensor_body`), not "Allow Physical activity permission"; no siren, not counted as an emergency unlock (L-B1) [B1] | |
| FIX1-5 | Settings → Emergency unlocks | The caption under "Used today" discloses strict mode: up to 3 a day; after one, for 30 minutes the siren starts right away with no warning or free time (`settings_emergency_caption`, L-B3) [B3] | |
| FIX1-6 | Stats after a few days of use (one day ≥ 1 h, one day with 0) | Every one of the 7 bars shows its watch time above it ("1h 5m" / "45m" style, "0m" on empty days; `stats_chart_value_hm` / `stats_chart_value_m`), readable in light and dark; TalkBack still reads the one chart description (L-B7) [B7] | |
| FIX1-7 | iOS: skip or deny notifications in onboarding, finish setup, get shielded; then allow notifications in iOS Settings and return | Home shows a "notifications are off" problem card with Open Settings; the shield subtitle tells you to open ShortsHunter to walk off the shield (`shield_subtitle_open_app`) and its button reads "Close" (`shield_close`) instead of "Walk to unlock" (that notification can't appear); after allowing, the card disappears and the normal subtitle returns [B2] | |
| FIX1-8 | Emergency unlock → disable and re-enable the accessibility service (or force-stop + re-enable) within 30 min → open Shorts | Siren at once: strict mode is seeded from the emergency log after a reconnect [A11] | |
| FIX1-9 | Cold start straight into a siren (service just enabled, Shorts on screen) | The emergency pill shows the real count within ~1 s without a step [A16] | |
| FIX1-10 | VoIP call (e.g. KakaoTalk / WhatsApp) starts during a siren; also an ongoing VoIP call while opening Shorts | Siren stops; no detection during the call (`AudioManager.mode` ≠ NORMAL, incl. communication mode) [A7] | |
| FIX1-11 | Daily free time > 0, watch Shorts across local midnight | At 00:xx a new free-time card appears (new day's allowance), no warning (L-A4) [A4] | |
| FIX1-12 | Restart the device or the service with a toggled-off target app in front, then switch to an enabled one | No alert before settings are loaded; the enabled target is detected afterwards [A6] | |
| FIX1-13 | Unlocked phone: start the Settings preview, then receive a call (heads-up); tap the preview during a ringing / active call | Preview stops at once (API 31+); nothing plays during a call; caption "Not available during a call." (`settings_preview_in_call`) [A9] | |
| FIX1-14 | Walk at normal cadence during a siren | Card keeps alternating red / dark red every 500 ms while steps and the progress bar update (no flash reset) [A5] | |
| FIX1-15 | TalkBack on the Settings sliders | Read as label + value text, e.g. "Steps to unlock, 100 steps", "Daily free time, Off" — never a percent [A10] | |
| FIX1-16 | Settings captions in 5 languages: Sleep mode; debug build → Developer section and onboarding step 2 | Sleep caption says vibration + bedtime card, no siren (`settings_sleep_caption`) [B10]; debug-dump caption and onboarding line mention on-screen text and the debug log (`settings_debug_dump_caption`, `onb_a11y_debug_dump`; = `accessibility_declaration.md` §4) [C8] | |
| FIX1-17 | iOS: change "Steps to unlock" while shielded, then open the walking screen | The walk total stays at the steps the shield started with [B9] | |
| FIX1-18 | iOS fresh install | Stats shows the empty-state text; Home "Today" shows 4 tiles; Settings › About › "Run setup again" restarts onboarding; onboarding has Skip on the notifications step, its consequence caption and a progress bar [B4, B6, B11] | |
| FIX1-19 | iOS: use a picked app until the 1-minute warning, close it before the shield and let the day end; open Stats next day | Totals show the "Days resisted" tile (`stats_tile_resisted_days`) with its caption "Days resisted: days you closed the apps after the 1-minute warning, before the shield." (`stats_resisted_caption_ios`); the count = days that ended after a warning without the shield [B8] | |

### v1.9 FIX2: fixes from the emulator runtime pass

Rows for `docs/modules/FIX2_RUNTIME.md` (Lead decisions L-R1..L-R4; `docs/reports/RUNTIME_EMULATOR_report.md` §4
findings in brackets).

| # | Check | Expected | Result |
|---|---|---|---|
| FIX2-1 | YouTube Shorts warning → HOME while YouTube auto-enters picture-in-picture; leave the PiP Short over the launcher; then expand it back to full screen | Superseded by FIX6-1 (L-R1 replaced by FIX6 L-P1: a Short in PiP still counts as watching); run FIX6-1 instead [B1] | |
| FIX2-2 | Signed out: on a Short open the comments → comment box → account-picker dialog appears during the warning; then close it | The warning keeps counting (no reset, resisted unchanged); after closing, the same countdown continues (L-R2) [B3]. Also try a full-screen bottom sheet of YouTube over a Short and note the result (FY1 open question) | |
| FIX2-3 | A Short is playing; disable and re-enable the accessibility service (or run `adb shell uiautomator dump`) without touching the screen | Warning within ~1 s without a swipe (L-R4) [B4] | |
| FIX2-4 | Window-list regression during a warning: pull the notification shade, open the comment keyboard, a chat head appears; then press Home, switch app, open Recents, open ShortsHunter; finally split screen with Shorts in one half | Shade / keyboard / chat head: warning continues. Home / other app / Recents / ShortsHunter: cancels. Split screen with Shorts visible: warning (L-R3) | |
| FIX2-5 | Settings sliders in light and dark mode | Filled part indigo, empty part neutral gray (no green); "Off" looks empty, 100 % looks full; tick marks visible (FY2) [U1] | |
| FIX2-6 | Settings and Home in 한국어 and 日本語 on Android 13+ and on ≤ 12 | Captions break between phrases, never inside a word, on 13+; unchanged rendering below 13 (FY2) [U3] | |
| FIX2-7 | Sleep mode start / end time | Material 3 24-hour clock dialog in brand colors with localized Cancel / OK (`components_time_cancel` / `components_time_ok`); OK saves, Cancel / back keep the old value; survives rotation; scrolls in landscape (FY2) [U5] | |
| FIX2-8 | Onboarding step bar in light and dark mode | Indigo progress on a neutral gray track, no green, no end dot; grows 1/5 → 5/5 with Next / Back (FY3) [U6] | |

### v1.10 FIX3: fixes from FINAL_V1 attempt 2

Mirrors the FIX3 rows of `CLAUDE_CODE_TODO.md` (FZ1, FZ2, FZ5; verdict issues in brackets).

| # | Check | Expected | Result |
|---|---|---|---|
| FIX3-1 | API 31+, Settings open: rotate; toggle dark mode; Language row → pick another language → back (API 33+, the original crash repro); with Developer options › "Don't keep activities" on, press Home and reopen | No crash in any case; the Preview button state stays right, and a ringing call still disables it live (FZ1) [B2 #1] | |
| FIX3-2 | Emulator without a step detector: `adb shell pm revoke com.shortshunter.app android.permission.ACTIVITY_RECOGNITION`; open Home; Settings › Run setup again → step 3. Then a phone with a sensor and the permission denied | No sensor: Home shows only the "Step sensor" card (no permission card); step 3 shows the sensor line and a plain "Next" (no grant button, no skip warning). Sensor present + permission denied: the permission card and grant flow as before (FZ1) [A2 #2] | |
| FIX3-3 | Shorts → siren → emergency unlock while staying on the Short → toggle the accessibility service off and on (or `adb shell uiautomator dump`, or kill the process and re-enable) within 30 min; then swipe home and reopen Shorts; repeat with the E6 gray card instead of the unlock | No siren on that same Short and none counted; reopening Shorts → siren at once (strict); with the E6 card, no second warning on the same Short (re-arm survives a reconnect, FZ5) | |
| FIX3-4 | iOS, daytime, free time 0 → emergency unlock, don't use the apps for 31 min, open ShortsHunter; repeat with free time 20 (shield after the free time ran out); then during bedtime | Home shows the standing shield ("Shield is up", Walk to unlock), never the bedtime line and not "Daily free time: 20 min"; during bedtime the bedtime line shows instead (L-Z2, FZ2) [B2-2] | |
| FIX3-5 | iOS in all 5 languages: Settings emergency caption, Home strict / "less than 1 minute" lines, the warning notification, setup intro ("100 by default"), notification copy; warning color | Core numbers shown correctly (en plural "1 minute"); warning color #B35C00 where used (L-Z1, FZ2) [B2-6] | |

### v1.11 FIX6: Shorts in picture-in-picture

Rows for `docs/modules/FIX6_PIP.md` (Lead decisions L-P1..L-P3; item 6). Human phone with YouTube Premium (auto-PiP);
mirrors the FIX6 row of `CLAUDE_CODE_TODO.md`.

| # | Check | Expected | Result |
|---|---|---|---|
| FIX6-1 | YouTube Short → warning → HOME (YouTube auto-enters picture-in-picture over the launcher); let it run into the siren; repeat and close the PiP (✕ or drag away) during the warning; repeat and close it during the siren | PiP: the warning card stays and the siren starts on schedule (L-P1). PiP closed during the warning → the warning ends within ~0.5 s, resisted +1 (L-P2). PiP closed during the siren → the siren continues (D1, stop-on-exit off) and watch time stops | |
| FIX6-2 | Regular (long-form) video → HOME → PiP over the launcher | No warning (= Y11) | |
| FIX6-3 | PiP Short during the warning → tap it back to full screen | Still Shorts: the same warning continues, nothing restarts | |
| FIX6-4 | Regular YouTube video in PiP; open Instagram Reels → warning; press Home (launcher + the YouTube PiP remain) | The warning ends, resisted +1: the YouTube PiP is not the app whose Short was on screen, so it counts as another app (L-P3) | |

### v1.12 FIX8: AdMob banner + UMP consent

Rows for `docs/modules/FIX8_ADS.md` (L-AD1..L-AD6; FA1 item 6, FA2). Debug builds always use Google's test IDs (D16);
never tap live ads. UMP debug geography and the test device hash are debug-only and must not exist in release.

| # | Check | Expected | Result |
|---|---|---|---|
| FIX8-1 | Debug build, network on: open Home, Stats, Settings; then go through setup ("Run setup again", every step), trigger the warning, siren, Sleep card, gray hint card and free-time card | Home / Stats / Settings: a Google **test** banner at the bottom, above the navigation-bar inset; all content scrolls fully above it. No ad in setup, in any overlay card, or over another app (L-AD1, **blocking**) | |
| FIX8-2 | Debug build with UMP `ConsentDebugSettings` geography EEA and the test device hash from logcat; fresh install → finish setup → Home; then Settings | Consent form appears on first Home, never during setup; no ad request before consent (slot collapsed). After consent the banner loads. Settings shows "Privacy options" (`settings_privacy_options`) → opens the UMP privacy options form; without EEA debug geography (outside the EEA/US-state regions) the row is hidden (L-AD2) | |
| FIX8-3 | Same setup as FIX8-2: decline / close the consent form; separately force a load failure (e.g. no fill) | Slot collapses to 0, no empty box (L-AD4); Home / Stats / Settings fully usable | |
| FIX8-4 | Airplane mode → launch app, open Home / Stats / Settings; open a Short → warning → siren → walk to unlock; network back on | Slot collapses, app works; warning, siren and step unlock unchanged; with network back a later visit may show the banner | |
| FIX8-5 | Home / Stats / Settings: rotate; switch dark mode; let an ad arrive after the screen is shown | Banner re-sizes to the width (adaptive), no crash; slot on the surface token with a 1 dp outline-variant top divider; no layout jump when the ad arrives (height reserved while ads can be requested, L-AD4) | |
| FIX8-6 | Banner loaded on Home → switch to YouTube Shorts → warning, siren, emergency unlock, incoming call, power button; Settings preview with a banner loaded | Alert flow, P4 stops (call / screen off), alarm-volume restore and the preview all behave exactly as without ads (**blocking**, P4) | |
| FIX8-7 | Setup step 2 (accessibility disclosure) and Settings in all 5 languages, largest font | `onb_a11y_not_stored` reads "… never sent anywhere. This app uses the internet only for ads on its own screens." (localized), equal to `accessibility_declaration.md` §4; the Settings privacy note (`settings_privacy_note`) shows; nothing clipped | |
| FIX8-8 | **Release** AAB built with the real `admob.properties`: `aapt dump permissions` (or the merger report); install and open Home | Permissions exactly as `play_listing_draft.md` §5 "Re-check before each release"; real (non-test) ad unit; no UMP debug geography / test device in the release code path | |
| FIX8-9 | Human, after the AdMob account exists (`closed_testing.md` A5-A6) | AdMob shows app-ads.txt "verified" for the app; the European and US state regulations messages are published | |

### v1.13 Pass criteria (v1 exit)

- §6 still holds (MVP). P4 rows are blocking: E1/E2/F7, M12-R1 (touch pass-through), M17-R7 (preview stops on screen
  off), iOS-7, FIX1-1 (no alert while the screen is off) and FIX1-3 (alarm volume restored after a force
  stop, D6) — any FAIL = no release. FIX3-1 (no crash on configuration changes in Settings) is also blocking.
- FIX8: FIX8-1 (no ad outside Home / Stats / Settings) and FIX8-6 (alert and P4 unaffected by ads) are blocking;
  FIX8-8 PASS before any Play upload.
- No false "left Shorts" in M16-1/M16-3/FIX2-2/FIX2-4 and every M16-2 cancel within ~0.3 s; a Short moved to PiP
  keeps alerting and closing the PiP ends the warning within ~0.5 s (FIX6-1).
- Stats rows (M13-*, M16-5, M16-8) lose at most 60 s of watch time; streak values match the definition (no siren and
  no emergency unlock).
- All M18 rows PASS in every locale; any untranslated or clipped string is a FAIL logged in `CLAUDE_CODE_TODO.md`.
- iOS rows run on a real iPhone (Screen Time does not work in the Simulator); iOS-1..iOS-14, FIX1-7, FIX1-17 and FIX1-18 PASS before TestFlight.
