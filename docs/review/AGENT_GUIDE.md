# Agent Guide

Read: `CLAUDE.md`, this file, `docs/01_SYSTEM_ARCHITECTURE.md` §2-§5, your `docs/modules/M<NN>_*.md`, and — for v1
modules — `docs/03_V1_GOALS.md`, `docs/04_DESIGN_SYSTEM.md` (UI/overlay/iOS modules), `docs/05_LOCALIZATION.md`
(any module with user-facing strings), and the `wiki_refs` pages in your assignment. Nothing else from `docs/modules/`. You may read (never edit) contract files
and source files your spec lists as inputs.

1. **Plan** — list each AC and how you will prove it (test name or "runtime-only: why").
2. **Implement** — only files in your ownership row. Match existing style; KDoc on public API; no speculative code.
   - UI: only design-system tokens/components (04 §2-§5); no color literals outside `ui/theme/**`.
   - Strings: every user-facing string in your `strings_<module>.xml`, added to `values/` (en) and `values-ko/` in the
     same change; plurals for counts; glossary terms (05 §5).
   - Design = function: no control without behavior, no behavior without a control (04 §1).
3. **Test** — pure logic gets JUnit4 tests (`org.junit.Test`, `org.junit.Assert.*`). No mocking libraries; write fakes.
4. **Verify** — `bash tools/verify/local_verify.sh` from your worktree root must end `BUILD SUCCESSFUL` with all
   tests passing, `lint: 0 errors`, `kotlin warnings: 0`. Paste the summary lines in the report.
   Also run `python tools/verify/l10n_check.py --locales ko` (waves 5-6; all locales from wave 7) and, for UI/overlay
   modules, `bash tools/verify/design_audit.sh` — findings in files you own must be zero.
   Failures in files you don't own: note in report `blocked_by`, don't fix.
5. **Check** — re-read every AC against the code. Check hard rules P1-P4 and the 04 §8 / 05 §6 items that apply.
6. **Report** — `docs/reports/<MODULE>_report.md` from the template. Append device/Mac-only items to
   `CLAUDE_CODE_TODO.md` (append-only, under the matching section) and add a row to
   `docs/release/runtime_test_plan.md` §v1 for every runtime-only AC (M18 owns that file — put the rows in your
   report under "runtime plan rows" instead if you are not M18).
7. **Commit** — in your worktree: `git add -A && git commit` with message `<MODULE> attempt <n>: <summary>`.
8. Final message to Lead: ≤10 lines — status, test counts, lint result, branch name, open questions.
9. **Wiki** — when the Lead forwards PASS: run the `wiki` skill *update* on the main checkout's
   `C:/dev/ShortsHunter/wiki/` (its own local git repo — not in your worktree), lint to 0 errors, and tell
   the Lead it is ready for the wiki-reviewer (`docs/02_DEVELOPMENT_WORKFLOW.md` §9). `wiki_refs` are read there too.
