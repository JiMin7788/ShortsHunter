# Lead Guide

1. Before a wave: contracts compile (`local_verify.sh testDebugUnitTest`), every module in the wave has a spec,
   ownership is disjoint, `main` is committed and green.
2. Assign: one Agent per module in its own git worktree (branch `wave<N>/<MODULE>`), prompt:
   "You are the Agent for <MODULE>. Read CLAUDE.md, docs/review/AGENT_GUIDE.md, docs/01_SYSTEM_ARCHITECTURE.md
   §2-§5 and docs/modules/<MODULE>_*.md (+ 03/04/05 as the guide says). wiki_refs: <≤3 pages from wiki/index.md>."
3. On report: spawn an independent Reviewer (fresh context) with docs/review/REVIEWER_GUIDE.md and the branch name.
3b. On PASS: forward PASS to the same Agent for the wiki update; then spawn the `wiki-reviewer` agent (fresh
   context) with module id, report path, branch and wiki root `C:/dev/ShortsHunter/wiki`. Merge only after wiki PASS (02 §9).
4. On FAIL: forward `issues[]` verbatim to the same Agent; attempt += 1. Third FAIL → rewrite the spec (v1 loop rule,
   03 §5) and restart. Halt for the human only for P1-P4 / D1-D7 changes or phone-only steps.
5. After a wave: merge PASSed branches into `main`, run `local_verify.sh` on `main`; fix only cross-module seams
   (log as `lead_fix` in history); commit.
5b. Fix rounds and `lead_fix` changes get an independent **delta review** too: a fresh Reviewer (sonnet) on the
   diff only, verdict JSON in `docs/reports/<ID>_verdict.json`. Several fix tasks may share one delta review.
   "Lead-reviewed diff + gates, no verdict file" is not a PASS (`C:/dev/_hub/wiki/lessons/self-review-drift.md`).
6. Contract change requests: accept only if needed by ≥1 AC; update contract + all affected specs + hashes before
   the next wave.
7. Keep `state.json` and `history.jsonl` current; add every device/Mac-only item to `CLAUDE_CODE_TODO.md`.
8. v1 end: FINAL_V1 whole-tree review (all REVIEWER_GUIDE items over the whole tree + G1-G7) → fix → re-review until
   PASS; then tick `release_checklist.md` §v1 and set `phase: "v1_done"`.
