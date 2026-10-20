# Runtime test report — Android emulator (v1 debug build)

Runtime tester run, 2026-10-21 (device clock 2026-10-20 20:28–21:40 local/GMT). Read-only on app source and docs;
this file is the only repo change. Not committed (Lead commits).

## 1. Environment

| Item | Value |
|---|---|
| Emulator | `emulator-5554`, `sdk_gphone64_x86_64`, Android 16 / API 36, Google APIs, build `BE2A.250530.026.F3` userdebug, 1080x2400 @ 420 dpi, gesture navigation, no keyguard |
| Sensors | 12 HW sensors (accel, gyro, mag, orientation, temp, proximity, light, pressure, humidity, …). **No `TYPE_STEP_DETECTOR` / `TYPE_STEP_COUNTER`** → every "stay past the wait" ends in the E6 path (gray hint, no siren). Not a bug. |
| YouTube | real app `com.google.android.youtube` **20.10.41** (versionCode 1553337840, system app), signed out, feed region KR |
| Fake targets | `com.instagram.android` (`.FeedActivity`, `.ReelsActivity`), `com.zhiliaoapp.musically` (`.MainActivity`), versionName `fake` |
| ShortsHunter | debug APK 0.1.0 (versionCode 1) from current tree: `bash tools/verify/local_verify.sh assembleDebug` → BUILD SUCCESSFUL (up to date). Fresh install (`adb uninstall` + `adb install`). Packaged app-string locales (aapt2): default (en) + `ko` only |
| Harness setup | `pm grant … ACTIVITY_RECOGNITION` (via onboarding flow + adb), `settings put secure enabled_accessibility_services …ShortsHunterService`, `accessibility_enabled 1`, `dumpsys deviceidle whitelist +com.shortshunter.app` |

**Evidence location** (temp, session scratchpad — copy what you need; do NOT copy `dumps*` into the repo, they
contain YouTube screen text, P2):
`C:\Users\pjm\AppData\Local\Temp\claude\C--dev-ShortsHunter\b6e167cc-fd7b-4287-a978-3a3626f0890f\scratchpad\runtime\`
(screenshots `*.png`, uiautomator XML `*.xml`, ScreenDumper files `dumps_all\youtube_*.txt`, `android_*.txt`).

**Harness notes for future runs**
- `uiautomator dump` registers a UiAutomation with flags=0x0, which **suppresses all accessibility services** while it
  runs: ShortsHunterService is unbound and rebound, so a running warning disappears (seen at 20:43:06.9 and reproduced
  at 20:45:20). Never dump the UI while testing the pipeline; overlay presence was checked with
  `dumpsys window windows` (window owned by `com.shortshunter.app` with `ty=ACCESSIBILITY_OVERLAY`).
- `settings put system user_rotation 1` does not rotate on API 36; use `cmd window user-rotation lock 1|0`.
- YouTube Shorts and the watch page are portrait-locked; rotation was tested on the fake Reels screen.
- Repeated `am start …ReelsActivity` stacks new instances; leave with BACK until Feed before re-testing.
- Vibration evidence: `dumpsys vibrator_manager`; audio: `dumpsys audio`, `cmd media_session volume --stream 4 --get`;
  calls: `adb emu gsm call <n>` / `adb emu gsm cancel <n>`.

## 2. Results

Totals: **31 PASS · 4 FAIL · 5 BLOCKED** (rows below; minor UI notes listed separately in §4).

| # | Check | Result | Evidence |
|---|---|---|---|
| 1a | Onboarding: 5 steps, Next disabled on step 2 until the service is on, status lines | PASS | `c1_onb1..5_light.png`. Step 2: Next gray, tap ignored (`c1_onb2_after_next_tap.xml`); "Agree and open settings" → `Settings$AccessibilitySettingsActivity`; after enabling, status "Off" → "On" and Next enabled on return (`c1_onb2_on_light.png`). Step 3: system dialog, Deny → "Allow in app settings" + red skip warning (`c1_onb3_denied.png`), opens App info; on return "Allowed". Step 4: opens battery list; on return "Applied". Step 5 "Get started" → Home. Settings → "Run setup again" → step 1; system Back steps back, exits app from step 1 (onboarding shows again until finished) |
| 1b | Home / Stats / Settings, light | PASS | `c1_home_light.png`, `c1_stats_light.png` (empty state), `c1_settings1..3_light.png`, `c3_stats_data_light.png` (7 bars W…T ending today, today green, totals, streak). No clipping, nothing under status/nav bars, list bottom padding OK. Margins 24 dp Home / 16 dp Settings+Stats match `04_DESIGN_SYSTEM.md` §69 |
| 1c | Home / Stats / Settings, dark (`cmd uimode night yes`) | PASS (minor UI note U1) | `c1_home_dark.png`, `c1_stats_dark.png`, `c3_stats_data_dark.png`, `c1_settings1_dark.png`, `c1_settings3_dark.png`. Readable contrast everywhere; slider inactive track issue → §4 U1 |
| 2a | Real YouTube Shorts: PROVISIONAL markers present, full height, visible | **PASS — markers confirmed** | 10 Shorts dumps (Shorts tab, 2 swipes, back-nav, re-entry): `reel_recycler`, `reel_player_page_container`, `reel_watch_player` all `[0,63][1080,2211]`, h = 0.90 of root, no `[hidden]`. Table in §3 |
| 2b | Markers absent on home feed, long-form watch page, search results (incl. Shorts shelf) | PASS | `youtube_203857_040` (empty home), `youtube_2047*` (16 home-feed dumps), `youtube_204237_374/204238_960` (watch page, `watch_player`/`player_view`), `youtube_204141_335/204146_530` (search with 2 `#shorts` thumbnails, ID-less Litho buttons). Only `reel_time_bar` present (not a marker, see §3). Overlay never shown (`c2_yt_search.png`, `c2_yt_longform.png`) |
| 2c | Home feed **with a Shorts shelf** | BLOCKED | Signed-out KR feed served no Shorts shelf in 16 scrolls; search-results shelf (2b) covers the "Shorts thumbnails in a list" case |
| 3a | Warning overlay on real Shorts, countdown ticks | PASS | `c3_yt_shorts_t1.png` (≤1.2 s after Shorts tab, "Leave within 3 seconds"), `c3_yt_shorts_t2.png` ("1 second", singular plural OK). Card frame `[31,84][1049,337]` = 12 dp sides, status bar 63 px + 8 dp top. Vibration: 3 × 250 ms on / 150 ms off, usage ALARM (`dumpsys vibrator_manager`, 28 entries) |
| 3b | Stay past the wait → E6 gray hint (no step sensor) | PASS | `c3_yt_shorts_t4.png` gray "Step sensor unavailable", auto-hidden by ~6 s (`t6`). Re-armed only after leaving Shorts (swipes on the same session do not re-trigger; re-entry via tab does, `c3_rearm_t1.png`) |
| 3c | Leave within the wait by pressing **HOME** → cancels | **FAIL** (needs Lead decision, bug B1) | YouTube 20.10.41 auto-enters PiP for Shorts on HOME (`dumpsys activity` `mode=pinned`). Warning keeps counting on the launcher (`c3_after_home_cancel.png`: "Leave within 10 seconds") and ends in the E6 hint over the launcher (`c3_pip2_end2.png`; on a phone with a step sensor = siren). Resisted not incremented |
| 3d | Leave within the wait by other routes → cancels, resisted +1 | PASS | YouTube Home tab (`c3_leave_tab_after.png`), another app (Settings, even with the Short in PiP: `c6_leave_to_settings.png`), Google Discover, Recents (O3), BACK to IG Feed, HOME from fake TikTok. Each cancelled at the next poll (≤1.2 s); resisted counter 0 → 7 matches the in-time exits |
| 3e | Home hero shows the live state | BLOCKED | By design opening ShortsHunter is "leaving Shorts" (MainActivity → GONE_NOW), so Warning / Allowed / Sleep are always cleared when Home becomes visible; Siren (the only state that survives leaving, D1) cannot start without a step sensor. Static hero states verified: Protected, "Watching Shorts and Reels" after TikTok off, red "Protection is off" → opens Accessibility settings (`c15_after_forcestop.png`) |
| 3f | Stats today increments (sessions, resisted, watch time) | PASS | Home/Stats: sessions 0 → 6 → 14 → 22 → 26 → 31, resisted 0 → 6 → 7, watch time 0 → 4 → 16 min; raw `stats.preferences_pb` `days=20746,31,7,0,0,0,1236044`. Survived process kill (`pm revoke`) and `am force-stop` |
| 4a | Fake Instagram: `.FeedActivity` no trigger, `.ReelsActivity` triggers | PASS | `c4_ig_feed.png` (no overlay 10 s), `c4_ig_reels_warn.png` (warning ≤1.5 s), BACK → Feed cancels |
| 4b | Fake TikTok `.MainActivity` triggers (whole app); toggle off stops it | PASS | `c4_tiktok_warn.png`; toggle off → hero "Watching Shorts and Reels" (`c4_home_tiktok_off.png`), TikTok 10 s no overlay; toggle on again → triggers without service restart (F9). No dump files for TikTok (`ls dumps`: 0 musically files) |
| 5 | Free time → teal card, no warning; Home free time left | PASS | Used **15 min** instead of 5 (today's watch time was already 6 min, so 5 min would have been used up). `c5_allowance_card.png` "You're on free time / Free time left today: 9 minutes", auto-hidden ≤4.5 s, no warning through 16.5 s (wait was 15 s), no vibration (no vibrator entry at 21:02). Home tile "Free time left 9 minutes" → "8 minutes" (`c5_home_free_left.png`). Reset to Off via slider |
| 6a | Notification shade during a warning → continues | PASS | `c6_shade_warning.png` (card stays, drawn above the shade), collapse → still counting (`c6_after_shade.png` "8 seconds") |
| 6b | Open ShortsHunter (MainActivity) during a warning → counts as leaving | PASS | Overlay gone ≤0.8 s after `am start …MainActivity` (`c6_open_app_cancel.png`) |
| 6c | Comments sheet over a Short (Y9) → still Shorts | PASS | `c6_y9_comments.png`, warning continued; dump `youtube_210557_824`: `reel_watch_player` shrinks to h 0.30 but `reel_recycler`/`reel_player_page_container` stay 0.90. Tapping a control under the card worked during the warning (P4 pass-through for the warning card) |
| 6d | Comment keyboard (IME) during a warning → no cancel | BLOCKED | Signed out: tapping the comment box opens YouTube's account-picker dialog instead of a keyboard (and that dialog cancels, bug B3) |
| 7 | Screen off during a warning | PASS | Overlay removed ≤0.6 s after `KEYCODE_POWER` (Asleep), no crash; after `KEYCODE_WAKEUP` back on the Short, a new warning ~1.2 s later (E1b warning variant). See O2 for the E6-hint case |
| 8a | `ko` (Home, Settings, Stats, overlay) | PASS (nit U3) | `c8_ko_home.png`, `c8_ko_settings2/3.png`, overlay `c8_ko_overlay_warning.png` "쇼츠 시청 감지!! / 14초 안에 나가세요", hint `c8_ko_overlay_hint.png`. No clipping |
| 8b | `ja` / `zh-Hans` / `zh-Hant` | BLOCKED (pending M18) | No ja/zh string resources in this build; app falls back to English but list joining is locale-aware → mixed strings, e.g. "Watching Shorts、Reels和TikTok" (`c8_ja_home.png`, `c8_zh-Hans_home.png`). `locales_config.xml` already offers all 5 in the system picker |
| 8c | Settings → Language row → system per-app language screen | PASS | Opens `com.android.settings/.localepicker.AppLocalePickerActivity` (`c8_language_system_screen.png`); "System default" → row "System default (English)" |
| 9 | Rotation with an overlay visible | PASS | Fake Reels + `cmd window user-rotation lock 1`: same overlay window re-laid out, frame `[31,84][2369,337]` in 2400x1080 (12 dp sides, status bar + 8 dp), countdown continued ("10 seconds" at 5.7 s), hint on time at ~15.7 s (`c9b_r2.png`, `c9b_r9.png`). See O1 for a one-off early hint |
| 10 | Crash / ANR scan, whole session | PASS | `logcat -b crash` empty (cleared at start), no FATAL/ANR in main/system, `dumpsys activity processes` no ANR, dropbox: no `data_app_crash`/`data_app_anr` (only system strictmode/boot entries) |
| X1 | E2: incoming call during a warning (`adb emu gsm call`) | PASS | Audio mode `MODE_RINGTONE`, overlay gone ≤1.2 s, no detection while ringing (5 s on Reels), call cancelled → warning restarts ~1.2 s (E2d) (`c10_call_ringing.png`, `c10_after_call.png`) |
| X2 | Disable the service during a warning | PASS | Overlay gone ≤1.2 s, no later hint, no sensor listener (`dumpsys sensorservice`), service rebinds when re-enabled |
| X3 | E3 sleep window (start moved to 21:00) | PASS | Indigo "It's bedtime" card immediately (`c13_sleep_card.png`), vibration at 21:25:16, still up at 18 s with no hint/siren, cleared on leaving. Start restored to 23:00 |
| X4 | Alert preview (D6) | PASS | Label "Stop" while playing (`c12_preview_playing.png`), MediaPlayer `usage=USAGE_ALARM` started, STREAM_ALARM 6 → 7 (100 %) → restored 6 after ~3 s |
| X5 | Home problem cards | PASS | `pm revoke` + battery whitelist removed → both red cards (`c3_home_problem_cards.png`), taps open Settings SPA pages, cards vanish on resume after fixing |
| X6 | L3 watch-time checkpoint | PASS | Watching Shorts 3 min: `watchMs` 1 055 967 → 1 115 972 → 1 176 002 → 1 236 044 (file rewritten ~once per minute); `am force-stop` at 21:37:06 → persisted 1 236 044 (≈6 s lost of ~186 s) |
| X7 | Debug dump on (D7, debug build) → files and format | PASS | `/sdcard/Android/data/com.shortshunter.app/files/dumps/<pkg-suffix>_<HHmmss_SSS>.txt`, header (window, nodes, markers, ids) + indented tree; 201 files |
| X8 | B6: dump off → no files | PASS | Count 201 before/after visiting YouTube and Reels with the toggle off, no `SH-Dump` log lines |
| X9 | P1: no INTERNET permission | PASS | `dumpsys package`: requested = VIBRATE, ACTIVITY_RECOGNITION, own receiver permission only |
| X10 | Y5: long-form landscape full screen | PASS | `c2_yt_fullscreen.png` (2400x1080), no overlay for 10 s |
| X11 | Y11-like: long-form mini player inside YouTube on the home feed | PASS | `c2_yt_home_feed.png`, no overlay |
| X12 | YouTube in-app dialog over Shorts | **FAIL** (minor, bug B3) | Account picker over the comments sheet → warning cancelled + counted as resisted; warning restarts when the dialog closes |
| X13 | Service (re)connects while a Short is already in front | **FAIL** (minor, bug B4) | After the rebind at 20:45:20 no detection for ~60 s on a playing Short; first swipe triggered at once (`c3_after_rebind_swipe.png`) |
| X14 | E6 hint text on a device without a step sensor | **FAIL** (minor, bug B2) | Permission granted, sensor missing, card still says "Allow Physical activity permission for steps"; Home shows no problem card |
| X15 | Siren, step unlock, emergency unlock, strict mode, siren hero, siren rotation/flash | BLOCKED | No step detector on the emulator (E6 path replaces every siren) |

## 3. YouTube view IDs (check 2) — for the M02 rules

Real YouTube 20.10.41, Shorts tab, root `[0,0][1080,2400]`, window class `android.widget.FrameLayout` (via tab) or
`…watchwhile.MainActivity` (via back-nav). IDs are `com.google.android.youtube:id/<name>`. Depth from root; h = height / root height.

| depth | class | id | bounds | h |
|---|---|---|---|---|
| 11 | FrameLayout | `pane_fragment_container` | [0,0][1080,2400] | 1.00 |
| 13 | FrameLayout | `fragment_container_view` | [0,0][1080,2211] | 0.92 |
| 14 | FrameLayout | `reel_watch_fragment_root` | [0,63][1080,2211] | 0.90 |
| 15 | FrameLayout | `reel_player_underlay` | [0,63][1080,2211] | 0.90 |
| 15 | ViewGroup | `reel_watch_refresher` | [0,63][1080,2211] | 0.90 |
| 16 | RecyclerView | **`reel_recycler`** (marker) | [0,63][1080,2211] | 0.90 |
| 17 | FrameLayout | **`reel_player_page_container`** (marker) | [0,63][1080,2211] | 0.90 |
| 18 | FrameLayout | `reel_player_page_content` | [0,63][1080,2211] | 0.90 |
| 19–23 | FrameLayout/RelativeLayout | `reel_player_overlay_v2_root`, `reel_player_overlay_container`, `reel_video_interactions`, `reel_player_overlay_layout`, `reel_player_footer_container`, `reel_right_footer`, `reel_player_top_section`, `reel_player_overlay_v2_scrims_vertical` | [0,63][1080,2211] | 0.90 |
| 24–25 | LinearLayout/FrameLayout | `reel_right_dyn_bar`, `reel_pivot_button` | right column | 0.41 / 0.07 |
| 15 | ViewGroup | **`reel_watch_player`** (marker; contains the SurfaceView) | [0,63][1080,2211] | 0.90 |
| 5 | ViewGroup | `reel_time_bar` (hidden SeekBar inside) | [0,0][1080,2400] | 1.00 — **on every YouTube screen** |

Variants observed:
- Mid-swipe: two `reel_player_page_container` ([0,63][1080,2204] h 0.89 and [0,2204][1080,2211]) — still matches.
- Comments sheet open: `reel_watch_player` [0,63][1080,783] **h 0.30**, `reel_recycler` / `reel_player_page_container` stay 0.90.
- Home feed, long-form watch page, search results (with Shorts shelf): none of the three markers; only `reel_time_bar`.
  Search-results Shorts thumbnails are ID-less Litho `Button`s.

**Verdict:** the three PROVISIONAL YouTube markers are confirmed on 20.10.41 (present, visible, ≥ 0.6 on Shorts;
absent elsewhere). Keep all three — `reel_watch_player` alone would miss the comments-sheet state.
`reel_watch_fragment_root` is a usable spare. **Never** add `reel_time_bar` (full screen on every YouTube page).
Instagram markers remain unconfirmed (only the fake app was available).

## 4. Bugs and findings

**B1 — HOME on YouTube Shorts does not count as leaving (YouTube auto-PiP)** · severity major / needs Lead decision
- Repro: open the YouTube Shorts tab → warning (wait 15 s for clarity) → press HOME. YouTube moves the Short into a
  PiP window over the launcher (`mode=pinned`). The warning keeps counting and ends in the E6 hint (siren on a real
  phone) while the Short plays in PiP. Touching the launcher does not cancel; opening any other app (Settings,
  Google Discover) or ShortsHunter does cancel even though the PiP stays.
- Evidence: `c3_after_home_cancel.png`, `c3_pip2_home.png`, `c3_pip2_end2.png`, `c6_leave_to_settings.png`,
  `c3_pip3_after_touch.png`; resisted unchanged.
- Suspected: `detect/ShortsHunterService.kt` / `detect/GoneFilter.kt` — after HOME the active root resolves to the
  YouTube PiP window (launcher focus but no a11y "active" switch until another window event), and the classifier
  compares marker height with the **PiP root** height, so markers pass the 60 % rule.
  `ShortFormClassifier` 60 % is relative to the root window, not the display.
- Decision needed: treat PiP Shorts as "still watching" (then make it consistent over other apps too) or as
  "left" (e.g. ignore roots whose window is in PiP / much smaller than the display via `getWindows()` /
  `AccessibilityWindowInfo.isInPictureInPictureMode()`). Runtime plan has no row for Shorts in PiP; F2 ("leave within
  3 s") fails today when the user leaves with HOME.

**B2 — E6 hint and Home blame the permission on devices without a step sensor** · minor
- Repro: device without step detector, permission granted → stay on Shorts past the wait → gray card "Step sensor
  unavailable / Allow Physical activity permission for steps"; Home shows no problem card, so the user cannot learn
  that sirens will never happen on this phone.
- Suspected: `effects/OverlayPresenter.kt` (`StepsUnavailableHint` uses one body string), `res/values*/strings_overlay.xml`
  (`overlay_steps_unavailable_body`), `ui/home/HomeStatus.kt` (activity card only checks the permission). Distinguishing
  the reason may need an `OverlayModel` change (Lead-owned `alert/AlertContracts.kt`).

**B3 — YouTube in-app dialogs over Shorts count as leaving** · minor
- Repro (signed out): Shorts → warning → open comments → tap the comment box → YouTube account-picker dialog →
  warning cancelled, resisted +1; close the dialog → a fresh warning starts.
- Effect: inflated "resisted" count and a reset countdown (no siren bypass, the warning restarts).
- Suspected: `ShortsHunterService.classifyActiveWindow` — `rootInActiveWindow` is the dialog window (same package,
  no reel IDs) → classified not-Shorts. Could keep the last result for small non-full-screen windows of the target
  package.

**B4 — No detection after the service (re)connects while a Short is already in front** · minor
- Repro: on a playing Short, rebind the service (e.g. enable it, or run `uiautomator dump`); nothing happens until
  YouTube emits another accessibility event (a playing Short emitted none for ~60 s); the next swipe triggers at once.
- Real-world: enabling the service while on Shorts, or the service process being restarted (LMK, `pm revoke`) mid-Short.
- Suspected: `ShortsHunterService.onServiceConnected` does not schedule an initial `classifyActiveWindow()`.

**Minor UI / copy notes**
- U1 Dark mode sliders: the inactive track is a saturated indigo and the active part a pale lavender, so an "Off"
  free-time slider reads as full (`c1_settings1_dark.png`). Light mode is fine. `ui/components/SettingsRows.kt` / theme.
- U2 Overlay card draws above the pulled-down notification shade and covers the top Quick Settings row while a warning
  is up (`c6_shade_warning.png`). Allowed by P4 (own card), but consider.
- U3 Korean: Compose breaks lines inside words ("개발용으로만 사|용하세요", `c8_ko_settings3.png`); consider word-based
  line breaking for ko.
- U4 Warning title says "Caught you watching Shorts!" on Reels and TikTok too (copy decision).
- U5 Sleep-time `TimePickerDialog` uses the legacy framework style (rectangular), brand indigo accent OK (`c13_timepicker.png`).
- U6 Onboarding progress track is light green with an M3 stop dot (`c1_onb1_light.png`); cosmetic.
- U7 Dev-only: Instagram dump files are named `android_*.txt` (package suffix); ScreenDumper's "same structure"
  signature ignores bounds, so resized trees (PiP, comments sheet) are not re-dumped.

**Observations (not filed as bugs)**
- O1 One early E6 hint (~5 s into a 15 s wait) on fake Reels right after a YouTube-Shorts-in-PiP-over-launcher state
  (`c9_portrait.png` → `c9_landscape.png`); not reproduced in two clean runs. Possibly linked to B1 state; watch for it.
- O2 If the E6 hint is showing when the screen turns off it stays until its 3 s auto-hide (ScreenOff from Idle stops
  nothing), and after wake the same Short does not re-trigger until leaving (`rearmRequired` survives ScreenOff).
  Matches E6/D3 wording ("re-armed after leaving Shorts"); confirm intent.
- O3 `am force-stop` on Android 16 also removes the service from `enabled_accessibility_services`; Home correctly
  shows the red hero. Plan §5 lists force-stop as a known bypass; the user must re-enable the service by hand.
- O4 Doc inconsistency: `runtime_test_plan.md` O1 lists TikTok under "No (other apps out of scope)", but D9 makes the
  TikTok family a whole-app target (default on).

## 5. Coverage vs `CLAUDE_CODE_TODO.md` "Runtime checks" and the runtime plan

`CLAUDE_CODE_TODO.md` rows (by leading label):

| Row | Emulator evidence | Still needs a real phone for |
|---|---|---|
| Final-review minor (floating windows) | Shade, Discover, PiP over launcher/Settings, Recents, in-app dialog (B1, B3) | Chat heads, Samsung Edge panel, unreadable `DEFAULT_INPUT_METHOD` |
| E6 deny permission | E6b path fully (gray card, no siren, re-arm after leaving); deny → Home card | Overlay path with permission denied on a phone that has a sensor |
| Execute runtime plan on phone | Partial, see plan table below | Everything siren/steps, real Instagram, Samsung battery |
| M06 CallStateMonitor | Ringing via `adb emu gsm call` stops + suppresses, call end resumes | Answered/outgoing call, VoIP mode, API < 31 poll path |
| M06 ScreenStateMonitor | Off/on received, no leak visible | — |
| M06 StepSensor | `start()` false path (no sensor) | Real step detector events, permission denied with sensor |
| M05 SirenPlayer | STREAM_ALARM set/restore + USAGE_ALARM via preview | Real siren, silent mode audibility, failure restore |
| M05 OverlayPresenter | Card over Shorts/Reels, countdown, update in place (same window warning→hint), removed after hide, touches below reach the app | Siren flash, emergency pill |
| M05 VibrationController | 3 × 250/150 ms, usage ALARM (`vibrator_manager`) | Felt intensity, API 26–30 |
| M05 StepsUnavailableHint | Gray card, ~3 s auto-hide | "Show within 3 s not hidden by stale timer" not exercised |
| M04 SettingsRepository | Values applied live; DataStore file rewritten | Kill + relaunch with non-default values; fresh-install defaults only seen at install |
| M04 / M14 EmergencyLogRepository | — (no siren → no emergency button) | All |
| M07 pipeline | Warning, cancel paths, shade, MainActivity, per-app toggle | Comment keyboard (BLOCKED), throttle timing not measured |
| M07 teardown + exceptions | Screen off, ringing, disable service during warning | Siren variants, volume restore after siren |
| M07 debug dump | Debug build on/off (X7, X8) | Release build (B7) |
| M07 HandlerTimer + AccessibilityUiNode | Delay fires once (3 s and 15 s); real tree/bounds classified | — |
| M09 onboarding/home | Full flow, gating, deny path, battery screen (AOSP), re-run, resume refresh | Samsung battery screen |
| M14 SettingsRepository v2 upgrade | — | MVP → v1 upgrade install |
| M14 TikTok whole app | Fake `com.zhiliaoapp.musically` on/off/leave | Real TikTok family apps |
| M13 StatsRepository persistence | Counts survive force-stop and process kill; 1 write / min while watching | Midnight rollover, 2 s coalescing during a siren |
| M12 overlay v2 look + P4 | Amber/gray/teal/indigo cards, 12 dp margins, inset + 8 dp, rotation re-place | Siren red flash + progress, emergency pill, nav-mode switch |
| M12 theme + splash | Window background light/dark, picker accent | Splash screen capture |
| M12 launcher icon | Icon renders in Pixel launcher circle mask (`c5_now.png`) | Themed icon, other launchers |
| M12 AlertPreview | X4 | Audibility |
| M17 navigation + theme | Rows, system back, edge-to-edge light/dark, en + ko | Predictive back gesture |
| M17 Home | Off hero → a11y settings, toggles text, problem cards, tiles incl. free time + emergency n/3 + streak | Siren hero (BLOCKED) |
| M17 Stats | Empty state, 7 bars ending today, totals, streak; TalkBack description present in the node tree ("Watch time, last 7 days: …") | Spoken TalkBack check |
| M17 Settings | Preview label, language row + "System default (…)", "Off" at 0 for free time | Vibration 0 label, emergency log dates, Android ≤ 12 |
| M17 Onboarding | en, TikTok lines in step-2 disclosure | ko onboarding screenshots |
| M16 GoneFilter | Shade, MainActivity, other app, PiP (B1) | Floating windows of other apps, keyboard |
| M16 free time wiring | Card, no vibration, watch time adds up across sessions | 1 min allowance running out while watching |
| M16 stats recording | Sessions, resisted, watch time | Sirens / steps walked |
| M16 TikTok + debug dump | No dump files for TikTok, YouTube/Instagram dump | — |
| M16 ServiceStatus | Idle/off states only | Siren live state (BLOCKED) |
| M16 L3 checkpoint | X6 | — |

`docs/release/runtime_test_plan.md` rows covered here: Y1, Y3, Y4, Y5, Y6, Y9 PASS; Y2 BLOCKED (no shelf);
Y7, Y8, Y10, Y11 (system PiP of long-form), Y12, Y13 not run; I1 + I4 PASS on the **fake** app only; O1 launcher PASS
(Chrome not run; TikTok row outdated, O4); O2 PASS; O3 PASS (Recents = leaving); F1 warning + vibration PASS, siren
BLOCKED; F2 PASS except HOME (B1); F3–F7 BLOCKED; F8 PASS (TikTok toggle); F9 PASS; E1a PASS; E1b warning variant
PASS, siren BLOCKED; E2a/E2b/E2d PASS with an emulated ringing call (warning variant); E2c not run; E3 PASS;
E4a–E4e BLOCKED; E6a partial (Home card); E6b PASS; B1–B5 need the phone; B6 PASS; B7 needs a release build.

## 6. Device state left behind

Light mode, portrait (`user-rotation lock 0`), app locale = system default, accessibility service enabled, permission
granted, battery whitelisted, debug dump **off**, wait 3 s, free time Off, sleep 23:00–07:00, all three targets on.
YouTube was force-stopped several times; its watch history now has a few Shorts/long-form entries.
