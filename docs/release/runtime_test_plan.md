# Runtime test plan (stage 5, manual, human-gated)

Executed by the human on their own phone (primary: Samsung Galaxy, One UI). Results go in the tables
(`Result` = PASS / FAIL / note). Rules: `docs/00_PROJECT_OVERVIEW.md` (P1-P4, E1-E6, D1-D7).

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
| O1 | Launcher, Chrome (incl. youtube.com/shorts in browser), TikTok, KakaoTalk | No (browser/other apps are out of scope) | |
| O2 | Notification shade pulled down over a Short | alert continues; no "left Shorts" (arch §6.4) | |
| O3 | Recents screen from a Short | treated as leaving (`<CONFIRM>`) | |

## 2. Core flow + decisions

| # | Case | Expected | Result |
|---|---|---|---|
| F1 | Open Short, stay | 3 vibration pulses + "쇼츠 시청 감지!!" overlay → siren after 3 s | |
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
| E6b | Device without step detector (if available) | same as E6a | |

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
| Disable accessibility service | Detection stops; Home shows 꺼짐 |
| Force-stop / uninstall the app | Ends everything |
| Mute alarm volume during siren | Siren forces volume (D6) — verify it can't be lowered `<record behaviour>` |
| Phone call / fake VoIP mode (E2) | Safety rule |
| Watch via mobile browser / other short-form apps | Out of scope (E5) |
| Shake phone to fake steps | Possible with step detector; record if trivial |

## 6. Pass criteria (stage 5 exit)

- All "Yes" rows in §1 detected within ≤ 2 s of the screen appearing; **0 false positives** in "No" rows across two
  runs (or each documented with a dump and an accepted rule change).
- All §2 and §3 rows PASS (P4 rows E1/E2/F7 are blocking: any FAIL = no release).
- B1/B3/B5/B7 PASS; B4 behaviour documented in onboarding/listing.
- No crash or ANR during the whole plan (check `adb logcat` for `FATAL`/`ANR` if connected).
- Results committed to this file or a dated copy; fails logged in `CLAUDE_CODE_TODO.md`.
