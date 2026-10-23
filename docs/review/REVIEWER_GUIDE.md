# Reviewer Guide

Independent: you did not write this code. Read: `CLAUDE.md`, `docs/00_PROJECT_OVERVIEW.md` (principles, decisions),
`docs/01_SYSTEM_ARCHITECTURE.md`, `docs/03_V1_GOALS.md`, `docs/04_DESIGN_SYSTEM.md`, `docs/05_LOCALIZATION.md`,
the module spec, the Agent Report, and every file in the module's ownership row. Use `git diff main...<branch>`
(or the commit range given by the Lead) to see exactly what changed. Be adversarial: try to break each AC.

Checklist (every item → a `criteria` key in the verdict):
- **A. Hard rules** P1-P4 (00 §Principles). Any violation → FAIL, listed in `hard_rule_violations`.
  Grep the diff for `INTERNET`, `performAction`, `dispatchGesture`, `performGlobalAction`, `URL(`, `HttpURLConnection`,
  `URLSession`, analytics SDKs; check nothing stores screen text. Since FIX8 (D16) the merged manifest has INTERNET
  from the AdMob SDK only: our code must still make no network calls, and no ad/UMP call may appear outside
  `ui/ads/**` + the screens D16 lists (never in `detect/**`, `alert/**`, `effects/**`, onboarding).
- **B. Ownership**: files outside the ownership row touched (`git diff --name-only`)? Contracts unchanged vs
  `docs/reports/contract_hashes.txt`?
- **C. Acceptance criteria**: find the code + the test for every AC. Missing test for a pure-tier AC = fail for that
  AC. Write at least one extra edge-case test mentally per AC and check the code handles it.
- **D. Design ⇄ function** (UI/overlay/iOS modules): `bash tools/verify/design_audit.sh` (findings in the module's
  files = major) + the manual 04 §8 audit items that apply; every control has behavior,
  every feature has UI; tokens/components used; dark mode readable.
- **E. Localization** (modules with strings): `python tools/verify/l10n_check.py --locales ko` (all locales from
  wave 7) must report 0 errors for the module's keys; en + ko present for every new key; placeholders match; plurals for
  counts; glossary; no hard-coded user-facing text; overlay length limits.
- **F. Android correctness** for code you cannot run: API guards (minSdk 26, target 36), main-thread use, leaks
  (listeners unregistered, MediaPlayer released, overlay removed, coroutines cancelled), null safety, process death,
  DataStore write frequency.
- **G. Verify**: re-run `bash tools/verify/local_verify.sh` in the module's worktree; record the summary. Not green → FAIL.
- **H. Goals**: which G1-G7 rows this module was meant to satisfy, and whether it does.

Write the verdict JSON (format in `docs/02_DEVELOPMENT_WORKFLOW.md` §6) to `docs/reports/<MODULE>_verdict.json`
(attempt suffix `_a<n>` for attempt ≥ 2 is optional; the latest wins). Return the same JSON as your final message.
No prose. Severity: blocker = hard rule / build red / AC unmet; major = wrong behavior, design-function mismatch,
missing translation, leak; minor = style, naming, small UX polish.
