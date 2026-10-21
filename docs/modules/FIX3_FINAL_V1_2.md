# FIX3 — fixes from FINAL_V1 attempt 2 (B2 FAIL, C2 PASS with minors; A2 pending)

Verdicts: `docs/reports/FINAL_V1_B2_verdict.json`, `docs/reports/FINAL_V1_C2_verdict.json` (issues 1-based).

## Lead decisions
- L-Z1 `alertWarning` becomes `#B35C00` (white text ≈ 4.7:1; WCAG for the 16 sp body). 04 §2, BrandPalette, iOS Theme.
- L-Z2 iOS Home state line is derived from the real state: bedtime line only when `inSleepWindow`; after a strict
  window ended with no free time left, on foreground send `.resync` (armLimit → standing shield, like Android's
  "after strict: normal flow"); tests in the core.

## FZ1 — Android UI (M17 files): B2-1 blocker (SettingsScreen call-mode listener removed twice → crash on config
change, API 31+): idempotent removal / DisposableEffect; runtime rows (rotate, dark mode, language, don't-keep-activities).
## FZ2 — iOS: B2-2 (L-Z2), B2-6 (format rule numbers from core constants), C2-5 (stats_empty_ios en "days resisted"),
L-Z1 iOS Theme.alertWarning.
## FZ3 — effects/theme (M12): L-Z1 BrandPalette.ALERT_WARNING + tests.
## FZ4 — M18: B2-4 runtime plan copy, B2-5 ko home_hero_off_title one wording on both platforms, C2-4 Play sleep copy.
## Lead: C2-1 (01 §1/§3/§6, 05 §2, M16 note), C2-2 (00 D3/E6/L-R rules, CLAUDE.md map, tools/runtime README),
C2-3 (M15:88), C2-6 (TODO hygiene), C2-7 (history/state), 04 §2 L-Z1.

## FZ5 — re-arm across a reconnect (FINAL_V1 A2 issue 3, Lead decision (a))
Persist the re-arm (synchronous prefs, set/cleared from onTransition); after connect apply it only to the first post-connect classification inside the strict window; otherwise drop it. Owner: FX1 agent (detect/**, alert/AlertController.kt, tests).
