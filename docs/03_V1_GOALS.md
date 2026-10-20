# 03 — v1.0 Goals, Feature Set and Definition of Done

Owner: Lead. Started 2026-10-21 after MVP (`phase: mvp_done`). Human request: improve from test results, add the
features needed to not fall behind competitors, keep design and function consistent, ship an iOS version, add
English / Japanese / Chinese, review rigorously and loop until every goal below is met.

## 1. Goals (each must be PASS in the FINAL_V1 verdict)

| ID | Goal | Measured by |
|---|---|---|
| G1 | **Competitor parity**: every row marked "v1" in §2 is implemented and tested | §2 rows → module AC → tests / runtime-plan rows |
| G2 | **Design ⇄ function consistency**: every visible control does what it says, every feature has a visible, discoverable UI, one design system everywhere (app + overlay + iOS) | `04_DESIGN_SYSTEM.md` §8 audit, Reviewer checklist §D |
| G3 | **Localization 100%**: en (default), ko, ja, zh-Hans, zh-Hant on Android; same 5 on iOS; no missing or untranslated strings, glossary-consistent | lint `MissingTranslation`/`ExtraTranslation`/`StringFormat*` = 0, `05_LOCALIZATION.md` §6 audit |
| G4 | **iOS app**: same product, adapted to what iOS allows (D11), same brand and copy, buildable on a Mac with documented steps | M15 AC; core package unit tests; build steps in `CLAUDE_CODE_TODO.md` |
| G5 | **Quality gates green**: `tools/verify/local_verify.sh` → BUILD SUCCESSFUL, all unit tests pass, lint 0 errors, 0 Kotlin warnings; every module verdict PASS; no blocker/major open | verify output in each report + FINAL_V1 |
| G6 | **Principles kept**: P1-P4 untouched by every new feature (no network, no screen text stored, no actions on other apps, calls/screen-off win) | Reviewer checklist §A, grep in FINAL_V1 |
| G7 | **Play-release ready**: targetSdk 36 (required since 2026-08-31), privacy policy + listing + accessibility declaration updated for v1 in all 5 languages | wave-4 Lead commit 36db703 (targetSdk), M18 AC, release steps in CLAUDE_CODE_TODO |

Runtime-only checks (device) stay in `CLAUDE_CODE_TODO.md` and `docs/release/runtime_test_plan.md`; they do not
block G1-G7 but every runtime-only AC must have a runtime-plan row.

## 2. Competitor parity matrix

Competitors surveyed 2026-10-21: AppBlock, NoScroll, one sec, Shorts Blocker (OSS), ScrollGuard, Pushscroll
(iOS), ScreenZen, Opal. Their Shorts/Reels blocking on Android uses the accessibility service (same as us).

| Capability | Who has it | ShortsHunter | Module |
|---|---|---|---|
| Detect YouTube Shorts + Instagram Reels only (rest of app usable) | AppBlock, NoScroll, one sec, Shorts Blocker | MVP | M02 |
| TikTok / Douyin | NoScroll, AppBlock (app block) | **v1** (whole app, D9) | M14 |
| Facebook Reels, Snapchat Spotlight | NoScroll, AppBlock | deferred: needs real dumps; no toggle until it works (G2) | — |
| Daily free time / time limit before blocking | NoScroll "Curious"/daily limit, AppBlock limits, Pushscroll earn-time | **v1** (D8) | M14, M16, M17 |
| Exercise to unlock | Pushscroll (push-ups/squats) | MVP (steps) — our core mechanic | M03 |
| Strict mode / limited emergency exits | AppBlock strict mode | MVP (3/day + 30 min strict) | M03 |
| Schedules | AppBlock | MVP partial (sleep window); full schedules deferred | M06 |
| Usage stats (time, attempts) | AppBlock, ScrollGuard, one sec, Pushscroll | **v1** (D10) | M13, M17 |
| Streaks | Pushscroll, Opal | **v1** (siren-free days) | M13, M17 |
| Haptics on/off | NoScroll | **v1** (vibration count 0 = off) | M14, M17 |
| Preview / test the alert | alarm apps | **v1** (3 s siren + vibration preview) | M12, M17 |
| Dark mode, polished brand, real app icon | all | **v1** (D13) | M12, M17 |
| Languages | most | **v1**: en, ko, ja, zh-Hans (CN/SG), zh-Hant (TW/HK) | M17, M18 |
| iOS app | Pushscroll, Opal, one sec (app-level only) | **v1** app-level (D11) | M15 |
| On-device only, no account, no internet permission | rare | MVP — differentiator, keep | all |
| Siren that must be walked off | none | MVP — differentiator, keep | — |
| Home-screen widget, Wear OS, cloud sync, accounts | some | out of scope (sync/accounts violate P1) | — |

## 3. v1 feature set (decided)

| # | Feature | Notes |
|---|---|---|
| F1 | Quality fixes from MVP tests/reviews | lint DataExtractionRules (done, M11); emergency log fail-closed before load (M14); fewer false "left Shorts" from floating windows (M16 GoneFilter) |
| F2 | targetSdk/compileSdk 36, AGP 8.10.1 | done in M11 |
| F3 | TikTok family (5 packages, whole app) + settings toggle | D9, `detect/TargetApps.kt` |
| F4 | Daily free time 0-120 min (default 0 = off) | D8; Allowed state; info card when free time starts |
| F5 | Stats: watch time, Shorts sessions, resisted (left during warning), sirens, steps walked, emergency unlocks; 7-day chart; streak + best streak | D10; counts only, 90 days, on device |
| F6 | Vibration 0-10 (0 = off) | range change only |
| F7 | Alert preview (3 s) in settings | uses the real siren/vibration adapters, restores alarm volume (D6) |
| F8 | Design system: brand palette light/dark, shared components, restyled overlay, adaptive + themed app icon | D13; `04_DESIGN_SYSTEM.md` |
| F9 | Localization en/ko/ja/zh-Hans/zh-Hant + per-app language (Android 13+) | `05_LOCALIZATION.md` |
| F10 | iOS app (Screen Time API) | D11; `docs/modules/M15_IOS.md` |
| F11 | Release docs v1 in 5 languages | M18 |

## 4. Waves

| Wave | Modules (parallel inside a wave) | Depends on |
|---|---|---|
| 4 | M11 platform + contracts v2 + guidelines + en/ko string split (Lead) | MVP |
| 5 | M12 design system & overlay v2, M13 stats, M14 core logic v2, M15 iOS (runs through wave 7) | wave 4 |
| 6 | M16 integration v2, M17 app UI v2 | wave 5 PASS (M12, M13, M14) |
| 7 | M18 localization (ja, zh-Hans, zh-Hant) + release docs v1 | wave 6 PASS |
| 8 | FINAL_V1 independent whole-tree review → fix → re-review until PASS | all |

## 5. Loop rule (v1)

`implement → local_verify.sh → self-check vs AC → independent Reviewer (fresh context) → PASS | FAIL`.
FAIL → the same Agent fixes `issues[]` (attempt + 1). On a third FAIL the Lead rewrites the spec (split or
simplify) and restarts the module at attempt 1 — the loop does not stop. Halt for the human only when a fix would
change P1-P4 or a D-decision the human owns (D1-D7), or needs the human's phone. FINAL_V1 repeats until it
returns PASS with zero blocker/major issues and G1-G7 all pass.

## 6. Definition of done (v1)

- `docs/reports/release_checklist.md` §v1 fully checked.
- `.agent-state/state.json` → `phase: "v1_done"`.
- Remaining device/Mac-only items listed in `CLAUDE_CODE_TODO.md` with exact commands.
