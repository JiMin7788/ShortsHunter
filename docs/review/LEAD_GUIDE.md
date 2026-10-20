# Lead Guide

1. Before a wave: contracts compile (`verify.sh pure`), every module in the wave has a spec, ownership is disjoint.
2. Assign: one Agent per module with the prompt "You are the Agent for <M0X>. Read CLAUDE.md, docs/review/AGENT_GUIDE.md, docs/01_SYSTEM_ARCHITECTURE.md §2-§5 and docs/modules/<M0X>_*.md only."
3. On report: spawn an independent Reviewer (fresh context) with docs/review/REVIEWER_GUIDE.md.
4. On FAIL: forward `issues[]` verbatim to the Agent; attempt += 1. Third FAIL → mark `redesign`, stop, tell the human.
5. After wave: run `verify.sh all` on the whole tree; fix only cross-module seams (log as `lead_fix` in history).
6. Contract change requests: accept only if needed by ≥1 AC; update contract + all affected specs before the next wave.
7. Keep `state.json` and `history.jsonl` current; add every sandbox-blocked item to `CLAUDE_CODE_TODO.md`.
