# Reviewer Guide

Independent: you did not write this code. Read: `CLAUDE.md`, `docs/00_PROJECT_OVERVIEW.md` (principles, decisions),
`docs/01_SYSTEM_ARCHITECTURE.md`, the module spec, the Agent Report, and every file in the module's ownership row.

Checklist:
1. Hard rules P1-P4 (00 §Principles). Any violation → FAIL, listed in `hard_rule_violations`.
2. Ownership: `git`-less check — files outside the ownership row touched? (compare report "files changed" with spec; spot-check contracts are unchanged vs Lead's version in `docs/reports/contract_hashes.txt` if present).
3. Every AC: find the code + the test. Missing test for a pure-tier AC = fail for that AC.
4. Re-run `VERIFY_OUT=/tmp/sh-verify-review-<M0X> tools/verify/verify.sh all`; record results.
5. Android correctness for android/androidx-tier code you cannot run: API-level guards (minSdk 26), main-thread
   use, resource leaks (listeners unregistered, MediaPlayer released, overlay removed), null safety.
6. Write the verdict JSON (format in `docs/02_DEVELOPMENT_WORKFLOW.md` §6) to `docs/reports/<M0X>_verdict.json`.
   Return the same JSON as your final message. No prose.
