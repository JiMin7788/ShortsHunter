# FP2 Agent Report — FIX4 attempt 1 (release docs + disclosure line)

Branch: `fix4/FP2` · Goals served: G5 (release readiness), G1 (parity of the disclosed behaviour) · Spec:
`docs/modules/FIX4_PIP.md` §FP2 (Lead decisions L-P1, L-P2), `docs/00_PROJECT_OVERVIEW.md` D14, plus a Lead
follow-up during the attempt: string `onb_a11y_other_apps` re-assigned to FP2, privacy wording, and new Lead decision
**L-P3** — a non-classifying target PiP window keeps "watching" only if it belongs to the same app whose Short was on
screen; otherwise it counts as another app.

## Statement → change

| Old statement (FIX2 L-R1) | Change |
|---|---|
| `accessibility_declaration.md` header: FIX2 note only | FIX4 (L-P1) note added: a Short moved to PiP still counts as watching; an enabled target's PiP window is read like its other windows; service description unchanged (still accurate); `onb_a11y_other_apps` drops its PiP example |
| §2 "Why events from all packages": no mention of the new event type | One sentence: FIX4 (L-P2) also subscribes to `typeWindowsChanged` (no content, no package); while Shorts is visible it only triggers a throttled re-check so closing a PiP Short is noticed. Declaration-relevant because `accessibilityEventTypes` changes |
| §2 Window list: "view structure is read only for … windows … that are not in picture-in-picture"; "A Short in picture-in-picture counts as 'left' (L-R1)" | Structure read for application windows of an enabled target, PiP window included (L-P1). A Short moved to PiP still counts as watching; a non-classifying PiP keeps the last result only if it is the same app whose Short was on screen, otherwise it counts as another app (L-P3); closing the PiP counts as "left"; L-P1 replaces L-R1. Other apps' windows, their PiP windows included, still only type / package / PiP flag. The FY5 quote paragraph notes that FIX4 removed the PiP example from `onb_a11y_other_apps` |
| `onb_a11y_other_apps` (5 locales, Lead follow-up): "(for example after you switch apps, or when a video shrinks to picture-in-picture)" | Example dropped, "for example after you switch apps" kept: en `(for example after you switch apps)`, ko `(예: 앱을 전환했을 때)`, ja `（アプリを切り替えたときなど）`, zh-Hans `（例如你切换应用后）`, zh-Hant `（例如你切換應用程式後）`; escapes kept. Mirrored verbatim in `accessibility_declaration.md` §4.1-§4.5 (all 5: the disclosure check compares every locale) |
| §5 video shot 6: "press Home while a Short plays in picture-in-picture → the warning stops" | Split out as step 7 (after review): return to a YouTube Short → Home → PiP → the warning continues; close the PiP → the warning stops; own caption |
| `privacy_policy_{en,ko,ja,zh-Hans,zh-Hant}.md` §2 window row: "…or a video shrunk to picture-in-picture, is the signal that you 'left'" (inaccurate now) | en: "Another app on screen (its picture-in-picture window included) is the signal that you 'left the short-form video'; a Short moved to picture-in-picture still counts as watching until you close it." ko: "화면에 다른 앱이 있으면(PIP 모드 창 포함) "숏폼을 벗어남"으로 처리하며, PIP 모드로 작아진 쇼츠는 닫을 때까지 계속 시청 중으로 봄." Same meaning in ja / zh-Hans / zh-Hant (ko is the primary text, the others are its translations; glossary terms PIP 모드 / ピクチャー イン ピクチャー / 画中画 / 子母畫面, ショート / Shorts) |
| `runtime_test_plan.md` FIX2-1: "a Short in PiP never alerts (L-R1)" | Expected → "Superseded by FIX4-1 (L-R1 replaced by FIX4 L-P1); run FIX4-1 instead [B1]" (row kept for traceability) |
| — | New §v1.11 FIX4 (item 6, mirrors the `CLAUDE_CODE_TODO.md` FIX4 row): FIX4-1 Short → HOME → PiP: warning stays, siren on schedule; PiP closed during the warning → ends within ~0.5 s, resisted +1; closed during the siren → siren continues (D1), watch time stops. FIX4-2 long video PiP → no warning (= Y11). FIX4-3 PiP Short back to full screen → still Shorts, nothing restarts. FIX4-4 (L-P3): regular YouTube video in PiP, Instagram Reels warning, Home → the warning ends, resisted +1 |
| Pass criteria: "a Short in PiP never alerts (FIX2-1)" | Section renumbered §v1.11 → §v1.12 (no live references; only the historical `M18_report.md` mentions an older number). Line now: "a Short moved to PiP keeps alerting and closing the PiP ends the warning within ~0.5 s (FIX4-1)" |

Checked and left unchanged (still accurate):
- `accessibility_declaration.md` §2 "for other apps it looks only at each window's type, picture-in-picture flag and
  package name"; §3 "collect or share" answer (window list = type, PiP flag, package); §4 apart from
  `onb_a11y_other_apps` (incl. `onb_a11y_read` and `a11y_service_description`).
- `runtime_test_plan.md` Y11 (PiP of a regular video → No) — matches L-P1; M17-R10 (quotes the unchanged
  `onb_a11y_read`).
- `play_listing_draft.md` Data safety note (l. 530): "TikTok detection and the 'left' signal use only the package
  names (and PiP flag) of the windows on screen; screen structure of YouTube/Instagram is discarded after each check"
  — still true (the PiP window's structure is YouTube/Instagram screen structure, already covered).
- `closed_testing.md`: no PiP statement.

## Review minors (PASS with minors, fixed)
- ko / ja privacy row now say "that app's PiP window" (그 앱의 PIP 모드 창 포함 / そのアプリのピクチャー イン
  ピクチャーのウィンドウを含む), matching en "its" and zh "其".
- Declaration §2: `typeWindowsChanged` "(no content, usually no package)".
- Declaration §5: the YouTube PiP part is its own step 7 with its own caption ("A Short in picture-in-picture is still
  being watched; closing it counts as leaving."), starting with "Return to a YouTube Short"; the intro notes the
  recording phone needs YouTube auto-PiP for Shorts (e.g. YouTube Premium). Later steps renumbered 8, 9.
- Declaration §2 168-char line rewrapped.
- Re-run: `check_release_docs.py` 0 findings; `l10n_check.py --strict-identical` 0 errors, 0 warnings.

## Files changed
- `app/src/main/res/values{,-ko,-ja,-b+zh+Hans,-b+zh+Hant}/strings_onboarding.xml` — `onb_a11y_other_apps` (re-assigned by the Lead)
- `docs/release/accessibility_declaration.md` — header note, §2 (events + window list + L-P3), §4 `onb_a11y_other_apps` (5 locales), §5 shot 6
- `docs/release/privacy_policy_en.md`, `_ko.md`, `_ja.md`, `_zh-Hans.md`, `_zh-Hant.md` — §2 window row
- `docs/release/runtime_test_plan.md` — FIX2-1 superseded, new §v1.11 FIX4 (FIX4-1..4), pass criteria §v1.12
- `docs/reports/FP2_report.md` — this report

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| Every docs/release statement of the old PiP behaviour updated to L-P1 | `grep -n -i "pip\|picture\|PIP\|L-R1" docs/release/*.md`: every remaining hit is new L-P1/L-P3 text, a historical "replaces L-R1" note, or a still-accurate §4 copy | PASS |
| Other apps' windows (incl. PiP) still only type / package / PiP flag; nothing stored or sent | declaration §2 window-list paragraph | PASS |
| `a11y_service_description` unchanged | not edited; disclosure check 0 mismatches | PASS |
| `onb_a11y_other_apps` without the PiP example, 5 locales, mirrored in §4 | resources + §4; l10n check and disclosure check below | PASS |
| L-P3 in the wording | declaration §2; runtime row FIX4-4 | PASS |
| EN / KO (and ja / zh) consistent | same change in all 5 privacy policies and all 5 string locales | PASS |
| Runtime rows for the PiP Short case (FIX4 item 6) | `runtime_test_plan.md` FIX4-1..FIX4-4 | PASS (runtime-only, human phone) |

## Verify
- `python docs/release/check_release_docs.py` → overlay / glossary / listing OK, `disclosure: 85 strings compared (5
  locales), 0 mismatches`, `== release docs check: 0 findings`.
- `python tools/verify/l10n_check.py --strict-identical` → `== l10n: 164 translatable keys, locales
  ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings`.
- `bash tools/verify/local_verify.sh` (after the string change) → `unit tests: 428/428 passed` · `lint: 0 errors, 7
  warnings` · `kotlin warnings: 0` · `BUILD SUCCESSFUL`.
- LF line endings kept on every changed file.

## Design system checklist
- n/a (copy only; one onboarding line gets shorter).

## Localization checklist
- Keys added: none. Key changed: `onb_a11y_other_apps` (en default + ko, ja, zh-Hans, zh-Hant), shortened only; no
  placeholders; escapes (`\'`, `\"`) kept. Privacy-policy edits use the glossary terms already in each file (05 §5);
  glossary check OK in ja / zh-Hans / zh-Hant, no wrong-script characters.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- FIX4-1..4 need the human's phone with YouTube Premium; covered by the existing FIX4 row in `CLAUDE_CODE_TODO.md`
  (not owned by FP2, not edited). Onboarding step 2 shows the shorter line in 5 languages (existing M17-R10 / M18 rows).

## Runtime plan rows
- FIX4-1, FIX4-2, FIX4-3, FIX4-4 (added in this module).

## Open questions / assumptions
- First pass left `onb_a11y_other_apps` unchanged (resources not owned, §4 must match them verbatim). The Lead then
  re-assigned the string to FP2 and asked to drop the PiP example; done in all 5 locales + §4.
- FIX4-4 (L-P3) is my construction of a reachable device scenario; the Lead may adjust it once FP1 lands.
- Assumed the ja / zh privacy policies must follow the ko primary text even though the brief named only en / ko.

## blocked_by
- none

## contract_change_request
- none
