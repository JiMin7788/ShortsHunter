# 00 — Project Overview

## Product

ShortsHunter is an Android (and, from v1, iOS) digital-wellbeing app. When the user watches YouTube Shorts,
Instagram Reels or TikTok, it
publicly "shames" them with vibration, a warning overlay and then an alarm-grade siren that only stops after
walking N steps. Differentiator vs AppBlock / BlockShorts / Pushscroll: siren alarm instead of blocking.
Personal use first, Play Store release considered.

## Core Flow (defaults; all configurable)

1. Shorts/Reels screen (or any TikTok screen, D9) detected.
2. Vibrate 3 pulses + warning overlay ("Caught you watching Shorts!" / ko "쇼츠 시청 감지!!").
3. Wait 3 s — leaving Shorts during this window cancels.
4. Still watching → siren starts.
5. Walk N steps (default 100) → siren stops.

Configurable: vibration count (0 = off), wait time, siren volume, unlock steps, sleep window, per-app enable,
D1 toggle, daily free time (D8). v1 adds stats/streaks (D10), alert preview, 5 languages, dark mode.

## Exceptions

| # | Rule |
|---|---|
| E1 | Screen off → stop everything immediately |
| E2 | Ringing / in call / VoIP call (`AudioManager.mode` ≠ NORMAL) → stop everything; ignore detection while true |
| E3 | Sleep window → no siren; vibration + overlay only, cleared on leaving Shorts |
| E4 | Emergency unlock button on the siren overlay: 3/day, logged with timestamp; next 30 min = strict mode (detection → siren immediately, no warning) |
| E5 | Only YouTube Shorts / Instagram Reels screens and TikTok-family apps (D9) trigger; other apps never trigger (they may still be on screen while a siren that is already running continues, see D1) |
| E6 | Step sensor or permission missing → no siren is started (it could not be walked off); a hint overlay explains why; treated as an unlock (not counted as emergency, re-armed after leaving Shorts or a screen off). Known bypass, tracked for stage 5 |

## Decisions (Lead, 2026-10-21 — changeable by human)

| ID | Decision | Rationale |
|---|---|---|
| D1 | Default: siren continues after leaving Shorts until steps are walked. Setting `stopSirenOnExit` (default false) flips it. | Otherwise "back button" defeats the whole mechanic. Kept as a setting because it was an open question. |
| D2 | Sleep window default 23:00–07:00, enabled. | Common default; user edits in settings. |
| D3 | After a step unlock while still on Shorts → warning restarts immediately (walking clears the siren, not the right to watch). After an emergency unlock → re-armed only after leaving Shorts or a screen off (FIX1 L-A1; inside the strict window the next session sirens at once). | Emergency exists to let the user get out of a real situation. |
| D4 | Accessibility service receives events from all packages (no `packageNames` filter) and drops non-target packages on line 1. | Needed to observe "left Shorts" when switching to launcher/other apps. |
| D5 | Overlays use plain Android Views (not Compose) via `TYPE_ACCESSIBILITY_OVERLAY`. | Compose in a service window needs a manual lifecycle owner; not worth it for 3 cards. |
| D7 | Debug dump mode exists only in debug builds (`BuildConfig.DEBUG`); release builds never dump and hide the toggle. | Keeps the release Data-safety answer "no data collected" true (M10 finding). |
| D6 | Siren sets `STREAM_ALARM` to `round(max * volume)` while playing and restores it on stop. | Alarm stream may be muted/low; restoring keeps it non-destructive. |
| D8 | Daily free time `dailyAllowanceMin` 0-120 (default 0 = off). While today's Shorts watch time is below it, detection enters `Allowed` (info card, no vibration/warning); when it runs out while watching, the normal flow starts. Order in detection: re-arm → sleep → strict → free time → warning. Strict mode (after an emergency unlock) ignores free time. | Parity with time-limit features (NoScroll, AppBlock, Pushscroll) while default keeps zero tolerance. |
| D9 | TikTok family (`detect/TargetApps.kt`, 5 packages) counts as Shorts in the whole app; one toggle, default on. | TikTok is short-form end to end; no fragile marker IDs. |
| D10 | Stats are on-device daily counters only (sessions, resisted, sirens, steps walked, emergency unlocks, watch ms), 90 days, no package names or screen content. Streak = consecutive days (today back) with 0 sirens and 0 emergency unlocks; exact beyond 90 days via two persisted counters (last unclean day, best streak). | P1/P2 hold; Data-safety answer stays "no data collected". |
| D11 | iOS adaptation: iOS has no API to read other apps' screens, so the iOS app works at app level through Screen Time (FamilyControls / DeviceActivity / ManagedSettings): daily free time on the selected apps → warning notification → shield ("siren" card + siren notification sound) → walk N steps (CMPedometer) to unlock for a grant period; 3 emergency unlocks/day + strict 30 min; bedtime = notification only. Same brand, copy and languages. iOS differences (iOS 17.4+): free-time changes apply from the next day, except while the apps have been shielded since the day started and were not used yet (R3; Screen Time cannot report partial usage); Home has no live "resisted today" (known at day end); denied Motion permission keeps the shield (emergency unlock / Settings) instead of E6's unlock. | Only legal and technical route on iOS; documented as a platform difference, not a feature gap. |
| D12 | compileSdk/targetSdk 36, AGP 8.10.1, Gradle 8.11.1, JDK 17-21 for Gradle. | Play requires target 36 for new apps/updates since 2026-08-31. |
| D13 | Brand theme with light/dark, dynamic color off; one design system (`04_DESIGN_SYSTEM.md`). | Consistent brand across devices, overlay and iOS. |
| D14 | "Shorts visible" = an app window of an enabled target classifies as short-form, picture-in-picture included (FIX6 L-P1: a PiP window that does not classify keeps the last result, so a Short moved to PiP stays Shorts; closing the PiP is leaving); a dialog of the same target app over Shorts is not leaving (L-R2). | FIX2 counted PiP as leaving; on a real device (YouTube Premium) HOME from Shorts keeps the Short playing in PiP, which made PiP a way around the alert. In-app dialogs must not reset the warning. |
| D15 | Alarm sound v1 "Shorts Patrol" (temporary, will be replaced): voice/whoop intro → comic siren loop that slows and drops in pitch as you walk → unlock fanfare + voice only when the steps are done. **ko (FIX7, human 2026-10-23):** a 60 s meme-voice medley loop starting at a random 5 s cue, no siren tone, no intro, no unlock sound. Assets + rules in `docs/06_SOUND.md`; swap = same file names. | Meme-able, shareable alarm; progress you can hear; reward on unlock (ko: the embarrassment stopping is the reward). |
| D16 | **Ads (FIX8, human 2026-10-23, P1 revised):** an AdMob anchored adaptive banner at the bottom of Home, Stats and Settings only — never in the alert overlay, onboarding, or any other app's window. UMP consent (GDPR/US states) before ads load; a "Privacy options" row in Settings when required. Debug builds always use Google's test ad IDs; release uses the IDs in the repo-root `admob.properties` (test IDs until the AdMob account exists). No ad SDK code runs in the accessibility service. iOS: no ads yet (parity gap, accepted). | Monetization requested by the human; banner on the app's own screens keeps the alert and the accessibility path ad-free and keeps screen data out of any SDK. |

## Principles (auto-FAIL)

- **P1** On-device detection: screen information, stats and settings never leave the device; the app's own code makes
  no network calls and has no analytics. The only network use is the Google Mobile Ads SDK + UMP consent SDK (D16):
  banner ads on the app's own screens; they never receive screen content, stats or settings. (Until FIX8: no INTERNET
  permission at all.)
- **P2** Screen content is read only to classify Shorts/Reels. Screen text is never persisted, except in debug dump mode (off by default, dev only, disclosed in onboarding).
- **P3** Never act on other apps: no `performAction`, `dispatchGesture`, `performGlobalAction`.
- **P4** Safety first: calls and screen-off always stop the alert; the siren never blocks touch input outside its own card.

## Scope

MVP (done) = stages 1–4 of the plan + stage 5/6 prep docs (runtime testing is human-gated):
detection, alert flow + exceptions, step & emergency unlock, settings, onboarding, release-prep docs.
v1 = `03_V1_GOALS.md` (TikTok, free time, stats/streaks, design system, 5 languages, iOS, targetSdk 36).
Still out of scope: walking-while-scrolling, unlock-loop escalation, Facebook/Snapchat (need real dumps),
widgets, accounts/sync (P1).

## Detection rules status

YouTube Shorts markers are **confirmed** (2026-10-21, real YouTube 20.10.41 on the emulator, `docs/reports/RUNTIME_EMULATOR_report.md`). Instagram Reels markers stay **PROVISIONAL** until confirmed with real dumps from the user's phone
(debug dump mode, `detect/ScreenDumper.kt`). See M02 and `CLAUDE_CODE_TODO.md`. TikTok needs no markers (D9).
