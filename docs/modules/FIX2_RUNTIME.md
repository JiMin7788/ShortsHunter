# FIX2 — fixes from the emulator runtime pass (`docs/reports/RUNTIME_EMULATOR_report.md` §4)

## Lead decisions
- L-R1 (B1, PiP) — **superseded by FIX6 L-P1 (2026-10-22): a Short in PiP counts as watching.** A Short shown in **picture-in-picture** is **not** "watching Shorts" (after FY1 review: PiP only —
  a freeform / pop-up-view window is a deliberate choice and counts as watching; known limitation: YouTube home inside
  a dialog-sized freeform window keeps the last result): pressing HOME / switching away while YouTube auto-PiPs counts as leaving. Rationale: the user's action is
  leaving; a siren for an auto-PiP would read as a bug (design = function), and the strict mode/D1 still cover
  deliberate re-entry.
- L-R2 (B3, in-app dialogs) A dialog / sheet of the **same target app** over Shorts does not mean "left": Shorts stays
  visible while a full-screen Shorts window of that app is still on screen (not in PiP).
- L-R3 Both are decided from the window list: enable `flagRetrieveInteractiveWindows` and classify over the visible
  application windows (`getWindows()`): Shorts visible ⇔ some window that is (a) TYPE_APPLICATION, (b) of an enabled
  target package, (c) not `isInPictureInPictureMode`, (d) whose root classifies as short-form. Fall back to
  `rootInActiveWindow` when the window list is empty. Screen structure is still read only to classify (P2); only
  window type / package / PiP flag of other apps' windows are looked at.
- L-R4 (B4) On (re)connect, run one classification once settings are loaded, so a Short already on screen is detected.
- YouTube markers are confirmed (runtime report §3): drop the PROVISIONAL note for YouTube in `ShortFormRules`, keep it
  for Instagram.
- Accepted / not fixed: U2 (overlay above the notification shade — P4 allows the own card), U4 (warning title says
  "Shorts" on Reels/TikTok — brand voice), U7 (debug-dump naming, dev only).

## FY1 — service (owner for FIX2: `detect/**`, `res/xml/accessibility_service_config.xml` (Lead re-assigns the flag
change), `detect/ShortFormRules.kt` comment)
B1/B3 via L-R3 with a pure decision function over a window snapshot list + tests (PiP over launcher → Gone; dialog
over Shorts → still visible; two windows; empty list fallback); B4 via L-R4 (test through VisibilityTracker if it owns
the "settings loaded" signal); runtime rows (PiP, dialog, reconnect).

## FY2 — design system (`ui/theme/**`, `ui/components/**`)
U1 dark-mode slider colors (no green secondaryContainer for neutral tracks), U3 phrase line breaking for ko/ja,
U5 Material 3 time picker in `TimeRow`.

## FY3 — app UI (M17 files)
U6 onboarding progress colors; audit of green (secondary) defaults in M17 screens.

## FY4 — release docs (M18)
O4 runtime plan (TikTok is a whole-app target), accessibility declaration §4 sync with the new debug-dump disclosure
(FX3), runtime-plan rows for FIX1/FIX2 from the FX1-FX3/FY reports, ja/zh re-review of every key added since M18.

## After the FY1 review (PASS, 6 minors)
- FY1 follow-up: rule 5 must not turn a system/IME/overlay-only list into Gone (shade exemption), `getRoot(0)` on
  API 33+ for non-inspected windows, B3 sheet runtime rows, test gaps.
- Disclosure widening (M18): "which app is open" → "which apps are on screen (incl. picture-in-picture)" in
  `a11y_service_description`, `onb_a11y_read`, `onb_a11y_other_apps` (5 locales; Lead re-assigns en/ko of these keys
  to M18 for this change), accessibility declaration §2/§3/§4 and the privacy policies.
