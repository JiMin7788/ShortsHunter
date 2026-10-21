# Runtime test report 2 — Android emulator (v1 debug build after FIX1 + FIX2)

Runtime tester pass 2, 2026-10-21 (device clock 2026-10-20 22:25 → 2026-10-21 01:28 GMT; a ~2 h 20 min pause
between 22:42 and 01:05 left a Short playing on screen). This file is the only repo change; nothing committed.
Pass 1: `docs/reports/RUNTIME_EMULATOR_report.md` (environment, harness notes, view-ID table).

## 1. Environment

| Item | Value |
|---|---|
| Emulator | `emulator-5554`, `sdk_gphone64_x86_64`, Android 16 / API 36, Google APIs, 1080x2400 @ 420 dpi, gesture nav, screen lock None (`locksettings get-disabled` = true, `isKeyguardShowing=false`) |
| Sensors | No `TYPE_STEP_DETECTOR` / `TYPE_STEP_COUNTER` → every "stay past the wait" ends in the E6 hint; no siren possible |
| YouTube | real `com.google.android.youtube` 20.10.41, signed out |
| Fake targets | `com.instagram.android` (`.FeedActivity`, `.ReelsActivity`), `com.zhiliaoapp.musically` (`.MainActivity`), unchanged from pass 1 |
| ShortsHunter | main @ `9d18d49` built in `C:\dev\ShortsHunter-wt\verify-rt` (Lead note: separate worktree to avoid Gradle lock contention): `bash tools/verify/local_verify.sh assembleDebug` → BUILD SUCCESSFUL, versionName **1.0.0** / versionCode 1. `adb install -r` over pass-1 data (permission, service, battery whitelist kept). No reinstall needed |
| Harness | screenshots + `dumpsys window windows` (overlay = window owned by `com.shortshunter.app` without an activity), stats from `run-as … cat files/datastore/stats.preferences_pb` (`days` row = `epochDay,sessions,resisted,sirens,steps,emergency,watchMs`), `dumpsys vibrator_manager`, `cmd media_session volume --stream 4 --get` (alarm volume; set with `cmd audio set-volume 4 <n>` — `media_session --set` is ignored on API 36), `adb emu gsm call/cancel`. **No `uiautomator dump`** used all session |

Evidence (temp, session scratchpad; not copied into the repo — YouTube screenshots show third-party content):
`C:\Users\pjm\AppData\Local\Temp\claude\C--dev-ShortsHunter\b6e167cc-fd7b-4287-a978-3a3626f0890f\scratchpad\runtime2\`
(175 files: `*.png`, `crash1_darkmode.txt`, `crash2_rotation_settings.txt`, `crash3_language_row.txt`, `crash_final.txt`,
contact sheets `grid_*.png`).

## 2. Results

Totals: **28 PASS · 3 FAIL · 3 BLOCKED** table rows (U5 counted as PASS for the dialog and FAIL for rotation; the
BLOCKED siren row bundles 5 plan rows FIX1-2/8/9/14 + L-A1). All 3 FAILs are one new crash bug (N1).

### 2.1 Pass-1 bugs (FIX2 rows)

| # | Check | Result | Evidence |
|---|---|---|---|
| B1a / FIX2-1 | YouTube Shorts warning → **HOME** within the wait → warning cancels, resisted +1 | **PASS** | 4 runs, overlay gone ≤ 1.2 s after HOME each time: `b1r_home_1s.png`, `b1p_home_1s.png`, `b1s_home_1s.png`, `b1t_home_1s.png`; stats resisted 8→9 (22:32:30), 9→10 (22:33:15), 10→11 (22:34:21), 11→12 (22:35:14). One earlier HOME after the wait had run out (E6 already shown) correctly did not count |
| B1b / FIX2-1 | A Short in **PiP** never alerts | PASS (partial, forced PiP) | YouTube 20.10.41 did **not** auto-enter PiP in this session (Shorts tab ×4, after force-stop, after swipes; long-form after skipping the ad also not; `dumpsys activity` no `mode=pinned`; appop PICTURE_IN_PICTURE = allow). Substitute: `am start --windowingMode 2 -n com.instagram.android/.ReelsActivity` → task `mode=pinned` bounds `[440,1495][1038,1831]`, no overlay, sessions unchanged 39 for 20 s (`pip_force_ig2.png`). Caveat: the forced pinned surface was not drawn, so this proves the window-list path only |
| B1c / FIX2-1 | PiP Short expanded back to full screen → warning starts | BLOCKED | No real auto-PiP; a second `am start --windowingMode 1` joined the pinned task instead of expanding it |
| B2 / FIX1-4 | No step detector, permission allowed → Home problem card, onboarding step 3 line, no-sensor hint body | **PASS** | Home red card "Step sensor / Not available — this phone can't count steps, so no siren can start. You only get warnings." (`b2_home_light.png`), onboarding 3/5 same card under "Allowed" (`u6_onb3_light.png`), hint "Step sensor unavailable / This phone can't count steps. Warnings only." (`b2_hint_c.png`); same in ko/ja/zh (`L_*_home1.png`, `L_*_ovl_hint.png`). Sirens stay 0 |
| B3 / FIX2-2 | Signed out: Shorts → comments → comment box → account-picker dialog during the warning; close it | **PASS** | Wait 30 s. Warning visible with the "Accounts / Add account" dialog ("Leave within 22 seconds", `b3_dialog_t1.png`), resisted unchanged (13 before/after), after BACK the **same** countdown continues ("15 seconds", `b3_after_close.png`, no reset) |
| B3b / FIX2-2 | Full-screen YouTube bottom sheet over a Short (FY1 open question) | PASS (= "still watching") | Comments sheet dragged to full height: warning keeps counting ("18 seconds", `b3s_fullsheet_t2.png`), resisted unchanged. Note for the Lead: a full-height same-app sheet counts as watching (the Shorts window is still listed) |
| B4 / FIX2-3 | Service disabled + re-enabled while a Short plays, no touch | **PASS** | Re-enabled 22:41:47.898 → overlay 22:41:48.699 (0.8 s), "Leave within 30 seconds" (`b4_after_rebind.png`) |
| FIX2-4 (part) | Window-list regression: shade keeps the warning; HOME / other app cancels | PASS (shade, HOME, open ShortsHunter) | Shade expanded 2.5 s then collapsed → still "9 seconds" (`r_shade_warning.png`, `r_after_shade.png`). Comment keyboard (signed out → dialog), chat head, split screen: not run (see §4) |
| U1 / FIX2-5 | Dark-mode sliders: filled indigo, empty neutral, Off looks empty | **PASS** | `u1_settings1_dark.png` (free time "Off" = empty gray track, vibration 3 = 3/10 filled), `u1_settings2_dark.png` (volume 100 % full). Light: `s_settings1_light.png` |
| U3 / FIX2-6 | Korean / Japanese captions break between phrases (API 36) | **PASS** | ko free-time caption "… 다 / 쓰면 …", debug caption "앱 파일 / 폴더와" (`L_ko_set1.png`, `L_ko_set3.png`); ja "…警告と / サイレンが…", "…この / 端末内に…" (`L_ja_set1.png`, `L_ja_set5.png`). API ≤ 12 not available → BLOCKED part |
| U5 / FIX2-7 | Sleep time picker = Material 3 24 h dial, Cancel keeps value | PASS (dialog) / **FAIL** (rotation) | Dark `u5_timepicker_dark.png`, light `u5_timepicker_light.png` (tonal 23:00 field, dial, Cancel/OK indigo); changed hour + Cancel → still 23:00 (`u5_after_cancel.png`). **Rotating with the dialog open crashes the app** (N1, `crash2_rotation_settings.txt`) |
| U6 / FIX2-8 | Onboarding progress: indigo on neutral gray, no green, no end dot, 1/5 → 5/5 | **PASS** | `u6_onb1_light.png` … `u6_onb5_light.png`, dark `u6_onb2_dark.png` (light-indigo on dark gray) |

### 2.2 FIX1 rows the emulator can run

| # | Check | Result | Evidence |
|---|---|---|---|
| FIX1-1 | Screen lock None; screen off with YouTube Short playing, and TikTok launched while off → no alert; after screen-on the flow starts | **PASS** | Off 01:12:04 (`mWakefulness=Asleep`), 6 polls over 17 s: no overlay, last vibration 01:11:35 (before off). Second run: off 01:12:52, `am start` fake TikTok twice while off → no overlay, no vibration. Wake → warning 1.5 s (YouTube) / 0.7 s (TikTok) later (`fix11_after_wake.png`, `fix11_tiktok_after_wake.png`) |
| FIX1-3 (preview) | Force-stop during the 3 s preview → alarm volume restored by MainActivity path and by service path | **PASS** | Baseline 2 → preview 7 → `am force-stop` → still 7 → relaunch app → **2** (01:09:14). Again: 2 → 7 → force-stop → HOME → re-enable service only (`pidof` new process, no activity) → **2** (01:09:36). Service had to be re-enabled by hand (force-stop removes it, pass-1 O3) |
| FIX1-3 (siren) | Same with a siren / overlapping preview + siren | BLOCKED | No siren without a step detector |
| FIX1-5 | Strict-mode caption under "Used today" | **PASS** | "You can use up to 3 a day. After each one, for the next 30 minutes the siren starts right away, with no warning or free time (strict mode)." (`s_settings3_light.png`); ko/ja/zh-Hans/zh-Hant equivalents in `L_*_set3/5.png` |
| FIX1-6 | Stats bars show per-day values, light and dark | **PASS** | "0m ×5, 1h 42m, 1h 8m" (`fix16_stats_light.png`, `fix16_stats_dark.png`); ko "0분 … 1시간 42분 1시간 8분", ja "0分 … 1時間42分 1時間8分", zh "0分 … 1小时42分 1小时9分". See nit N4 (crowding) |
| FIX1-13 | Preview vs. emulated call (`adb emu gsm call 5551234`) | **PASS** | Ringing: button disabled + "Not available during a call." (`fix113_tap_in_call.png`), tapping it plays nothing (alarm stays 2). Preview playing (7) → call starts → stopped and restored to 2 within 1.2 s. After `gsm cancel` the button is enabled again (`fix113_after_call.png`) |
| FIX1-16 | Sleep caption + debug-dump caption + onboarding debug-dump line, 5 locales | **PASS** | en `set_sleep2.png`, `s_bottom.png`, `u6_onb2_light.png`; ko/ja/zh `L_*_set*.png`, `O_*_2b.png` |
| FIX1-2 / FIX1-8 / FIX1-9 / FIX1-14 / L-A1 | Strict window after emergency unlock + screen off/on (L-A1), seed after reconnect, cold start into a siren, flash cadence | BLOCKED | All need a siren (no step detector). L-A1 can only be partly observed: after screen off/on on the same Short a **new warning** starts (FIX1-1 run), i.e. the re-arm is cleared on ScreenOff as L-A1 requires; the strict-mode half needs a real phone |

### 2.3 Localization (`cmd locale set-app-locales … --locales <tag>`)

| # | Locale | Result | Evidence |
|---|---|---|---|
| L-ko | Home, Stats, Settings (all sections), onboarding 1-3, warning + hint overlay | **PASS** | `L_ko_*.png`, `grid_onb_ko.png`. All Korean, no clipping; language row "한국어" |
| L-ja | same | PASS (nit N2) | `L_ja_*.png`, `grid_onb_ja.png`, overlay "ショート視聴、見つけました！ / 3秒以内に離れてください". Hint body wraps leaving a lone "す" on line 2 (`L_ja_ovl_hint.png`) |
| L-zh-Hans | same | PASS (nit N3) | `grid_zh-Hans.png`, `grid_onb_zh-Hans.png`, overlay "抓到你在看 Shorts 了！". Home hero breaks inside "（抖 / 音）" (`crop_zh_hero_chart.png`) |
| L-zh-Hant | same + overlay over real YouTube Shorts | **PASS** | `grid_zh-Hant.png`, `grid_onb_zh-Hant.png`, `L_zh-Hant_ovl_yt.png` ("抓到你在看 Shorts 了！ / 請在2秒內離開") |

No mixed-language strings in any locale (pass-1 8b "Watching Shorts、Reels和TikTok" is gone: ja "ショート、リール、TikTok を見張っています", zh-Hans "正在监测 Shorts、Reels和TikTok（抖音）",
zh-Hant "正在監測 Shorts、Reels和TikTok"). Overlay titles/bodies fit on the card in all 5 locales.
Not run: largest font size (M18-1), phone-language fallback matrix (M18-3), every overlay card per locale (siren,
emergency pill, sleep, free time 120 min — only warning + hint per locale here; teal free-time and indigo sleep cards in en).

### 2.4 Regression smoke

| # | Check | Result | Evidence |
|---|---|---|---|
| R1 | Fake TikTok triggers; toggle off → no alert 5 s, hero "Watching Shorts and Reels"; toggle on → triggers at once | **PASS** | `fix11_tiktok_after_wake.png`, `r_home_tiktok_off.png`, `r_tiktok_off_noalert.png`; re-enabled: overlay at first 0.5 s poll |
| R2 | Fake Instagram Feed no trigger (6 s), Reels triggers | **PASS** | `r_ig_feed.png`, `r_ig_reels_rot.png` |
| R3 | Free time → teal card, no vibration, no warning | **PASS** | Free time set near max (today already 1 h 8 m): "You're on free time / Free time left today: 52 minutes" (`r_freetime_card.png`), card gone and no overlay at 6.3 s, no vibration entry after 01:14:13. Reset to Off (`r_freetime_off.png`) |
| R4 | Notification shade over a warning keeps it | **PASS** | see FIX2-4 |
| R5 | Rotation with a card visible | **PASS** | Fake Reels + `user-rotation lock 1`: frame `[31,84][2369,337]` in 2400x1080, countdown continues ("1 second", `r_ig_reels_rot.png`) |
| R6 | E3 sleep window (incidental, 01:06 inside 23:00–07:00) | PASS | Indigo "It's bedtime" card (`b2_hint_a.png`), no hint; Sleep then switched Off for the rest of the run |
| R7 | Day rollover while watching (incidental, M13-4) | PASS | Short left on screen across local midnight: `days` rows `20746,…,6166082` and `20747,…,3890216` (watch time split at midnight; Stats T = 1h 42m, W = 1h 8m) |
| R8 | No crash / ANR all session | **FAIL** (N1) | `logcat -b crash`: 3 FATAL, all the same `IllegalArgumentException` from `SettingsScreen.kt:317` (22:27:09 dark-mode switch, 22:29:47 rotation, 01:27:47 language row). dropbox `data_app_crash` ×2 (+1 after). No ANR, no service crash other than the process dying with the activity (service auto-restarted in 1 s each time) |
| R9 | Language row → per-app language change (M17-R8) | **FAIL** (N1) | `crash3_language_row.txt`: Settings → App language → system picker → locale changed → BACK → app crashes to the launcher |

## 3. Bugs

**N1 — Settings crashes on any configuration change on API 31+ (dark mode, rotation, per-app language)** · severity **major** (crash in the main language-change flow)
- Repro: open Settings → (a) `cmd uimode night yes` / toggle dark theme, or (b) rotate (e.g. with the time picker open),
  or (c) tap App language → pick a language in the system screen → back. The activity is destroyed/recreated and the
  process dies: `java.lang.IllegalArgumentException: attempt to call removeOnModeChangedListener on an unregistered
  listener at … SettingsScreenKt.listenModeChanges$lambda$28(SettingsScreen.kt:317)` via
  `rememberCallAudioMode … onStopOrDispose` → `LifecycleStartEffectImpl … onDispose` during `performDestroy`.
- Not hit when leaving Settings with back (composition disposed while STARTED) or HOME/return (ON_STOP → ON_START);
  hit whenever ON_STOP is followed by composition dispose without ON_START, i.e. every activity recreation while the
  Settings screen is shown. Home and Stats survive the same config changes (`fix16_stats_dark.png`, Home rotation).
- Suspected cause: `ui/settings/SettingsScreen.kt` `rememberCallAudioMode()` (lines ~294-318, FIX1 A9):
  the `onStopOrDispose { unregister?.invoke() }` runs once on ON_STOP and again on dispose (lifecycle-runtime-compose
  2.8.3), and `AudioManager.removeOnModeChangedListener` throws on the second call. Fix direction: make the remove
  idempotent (flag/null-out after the first call, or catch `IllegalArgumentException`), or register in a
  `DisposableEffect` with a `LifecycleEventObserver`. Needs a regression row: config change while Settings is open.
- Owner: M17 (`ui/settings/**`). Evidence: `crash1_darkmode.txt`, `crash2_rotation_settings.txt`, `crash3_language_row.txt`.

**N2 — ja steps-unavailable hint wraps with a single orphan character** · nit
- `overlay_steps_no_sensor_body` ja "この端末は歩数を数えられません。警告のみです" (22 chars, within the CJK ≤ 24 rule)
  renders as two lines with "す" alone on line 2 at default font (`L_ja_ovl_hint.png`). Overlay TextViews in
  `effects/OverlayPresenter.kt` (~223-229) have no phrase line-break; shorten the ja string (e.g. drop "この") or apply
  `LineBreakConfig` word style on API 33+. Owner: M12 / M18.

**N3 — zh-Hans Home hero breaks inside "（抖音）"** · nit
- "正在监测 Shorts、Reels和TikTok（抖 / 音）" (`crop_zh_hero_chart.png`). FY2 phrase breaking covers ko/ja only;
  `home_app_tiktok` = "TikTok（抖音）". Options: non-breaking join, or shorter zh-Hans app label on Home. Owner: M17 / M18.

**N4 — Stats value labels crowd in CJK** · nit / risk
- Adjacent labels "1小时42分" / "1小时9分" and ko "1시간 42분" / "1시간 8분" nearly touch at 1080 px (`crop_zh_hero_chart.png`,
  `L_ko_stats.png`); ≥ 10 h days or larger font scales will likely overlap. `ui/components/WeeklyBarChart.kt`
  (FIX1 B7): consider a compact format ("1:42") or a smaller/auto-sized label.

**Not reproduced / closed from pass 1**: B1 (HOME cancels; PiP half see B1b/B1c), B2, B3, B4, U1, U3, U5 (except N1),
U6, 8b mixed strings — all fixed as observed above. O1 (early hint) not seen again.

## 4. Covered by the emulator vs. needs a phone (updated)

| Area | Emulator (pass 1 + 2) | Still needs a real phone |
|---|---|---|
| Detection, real YouTube 20.10.41 | Markers confirmed (pass 1 §3); Shorts tab, swipes, comments sheet, full-height sheet, account-picker dialog (B3), long-form/search/home negative | Home-feed Shorts shelf (Y2), auto-PiP of a Short (did not occur in pass 2), signed-in comment keyboard (M16-3), newer YouTube versions |
| Leaving Shorts (GoneFilter + window list) | HOME, other app, Recents, YouTube tab, ShortsHunter, shade (stays), screen off, forced pinned window | Real PiP → full-screen (FIX2-1), chat heads / Edge panel / floating windows (M16-1), split screen (FIX2-4), freeform |
| Reconnect / settings gate | B4 rebind on a playing Short (0.8 s) | FIX1-12 restart with a toggled-off target in front |
| Screen off (FIX1-1, P4) | No alert with lock None while YouTube plays and TikTok is launched; flow resumes on wake | With a real lock screen + AOD, OEM wake paths |
| Alarm volume guard (FIX1-3, D6) | Preview + force-stop → restored via MainActivity and via service connect | Siren + force-stop, preview overlapping a siren |
| Calls | Ringing (`gsm call`) stops warning (pass 1) and preview; preview disabled with caption | Answered/outgoing call, VoIP/communication mode (FIX1-10) |
| Sirens, steps, emergency, strict mode | — (no step detector; E6 hint path fully covered incl. no-sensor copy) | FIX1-2, FIX1-8, FIX1-9, FIX1-14, L-A1 strict half, M14-3/6, M16-5/7, M17-R4/R9 emergency log, siren flash/pill |
| Stats | Sessions, resisted, watch time, checkpoint, midnight split (R7), per-day labels | Sirens/steps/emergency counts, streak reset after a siren |
| UI / design | Light + dark Home/Stats/Settings/onboarding, sliders, M3 time picker, progress bar, rotation of the overlay | Predictive back, themed icon, splash capture, Android ≤ 12 (no language row, legacy line breaking), TalkBack spoken output (FIX1-15) |
| Localization | ko/ja/zh-Hans/zh-Hant: Home, Stats, Settings, onboarding 1-3 + 5, warning + no-sensor hint over Shorts | Largest font size (M18-1), phone-language fallback (M18-3), all overlay cards per locale (siren, emergency 0/3, free time 120 min, sleep) (M18-2), a11y service label/description screen (M18-5) |
| Stability | No ANR; 3 crashes = N1 | Long-running battery/Doze survival (Samsung), LMK restarts |

## 5. Device state left behind

Light mode, portrait (`user-rotation lock 0`), app locale = system default, service enabled and bound, permission
granted, battery whitelisted, wait **3 s**, free time Off, **Sleep mode Off** (was On 23:00–07:00 in pass 1; times kept),
stop-on-exit Off, all three targets on, debug dump Off, alarm volume 6/7 (restored). Onboarding completed (re-run 5×).
YouTube force-stopped; fake Instagram force-stopped.
