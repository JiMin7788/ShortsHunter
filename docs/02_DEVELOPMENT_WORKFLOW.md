# 02 — Development Workflow

## 1. Roles

| Role | Does | Never |
|---|---|---|
| Lead | Owns contracts + docs, assigns modules per wave, runs integration verify, updates state | Implements module code (except M01/contracts/fixes listed in history) |
| Agent | Implements ONE module from its spec, writes tests, runs `local_verify.sh` (MVP: `verify.sh`), writes report | Edits files outside its ownership row; reads other module specs |
| Reviewer | Independent: reads spec + report + the module's files, re-runs verify, returns JSON verdict | Edits code; writes prose |

## 2. Loop per module

```
implement → test (local_verify.sh; MVP: verify.sh) → check (self-check vs acceptance criteria) → review (Reviewer JSON)
   PASS  → wiki update (Agent) → wiki-reviewer → module done, Lead merges and advances (§9)
   FAIL  → Lead re-issues with issues[] (same Agent context if possible); attempt += 1
   attempt == 3 and FAIL → NEEDS_LEAD_REDESIGN → (MVP) halt that module, Lead reports to human
                                               → (v1) Lead rewrites the spec and restarts at attempt 1 (03 §5)
```

## 3. Waves (parallelism)

| Wave | Modules (parallel) | Depends on |
|---|---|---|
| 0 | M01 skeleton + contracts + tooling (Lead) | — |
| 1 | M02, M03, M04, M05, M06, M10 | contracts |
| 2 | M07, M08, M09 | wave 1 PASS |
| 3 | Lead integration verify + final independent review + release checklist | wave 2 PASS |
| 4-8 | v1: see `03_V1_GOALS.md` §4 (M11-M18, FINAL_V1) | MVP |

Modules in one wave only touch disjoint files, so they run concurrently. v1: each Agent works in its own git
worktree (branch `wave<N>/<MODULE>`); the Lead merges PASSed branches into `main` (conflict-free by ownership).

## 4. Verification commands

v1 (local machine, authoritative — run from the repo or worktree root in Git Bash):
```
bash tools/verify/local_verify.sh                       # testDebugUnitTest assembleDebug lintDebug
bash tools/verify/local_verify.sh testDebugUnitTest     # quick loop while implementing
```
Green = `BUILD SUCCESSFUL`, all unit tests pass, `lint: 0 errors`, `kotlin warnings: 0`. Paste the summary lines
into the report. A compile error in a file you don't own → do not fix; report it under `blocked_by`.
MVP sandbox (no Gradle): `VERIFY_OUT=/tmp/sh-verify-<MODULE> tools/verify/verify.sh all`.

## 5. Agent Report (write to `docs/reports/<MODULE>_report.md`)

Use `docs/reports/AGENT_REPORT_TEMPLATE.md`. Mandatory: files changed, criteria → evidence map,
verify output summary (pass/fail counts, tiers), unverified items, open questions, contract_change_request.
v1 adds: design-system checklist (04 §8 items that apply), localization checklist (05 §2-§3), and the G-goals the
module contributes to.

## 6. Reviewer verdict (write to `docs/reports/<MODULE>_verdict.json`, JSON only)

```json
{"module":"M03","attempt":1,"verdict":"PASS|FAIL|NEEDS_LEAD_REDESIGN",
 "hard_rule_violations":[],
 "criteria":{"AC1":"pass","AC2":"fail: <reason>"},
 "verify":{"pure_tests":"12/12","android_compile":"ok|fail|n/a","unverified_files":[]},
 "issues":[{"severity":"blocker|major|minor","file":"path","line":0,"problem":"...","fix":"..."}]}
```
PASS requires: no hard-rule violation, all AC pass, verify green for the module's tier, no blocker/major issue.
Minor issues alone do not fail a module; Lead may batch them.
Fix rounds (FX/FY/..., `lead_fix`) need a verdict file as well — a diff-only delta review is enough (LEAD_GUIDE 5b).

## 7. State

`.agent-state/state.json`:
```json
{"phase":"wave1","current_wave":1,"modules":{"M02":{"status":"in_progress|review|pass|fail|redesign","attempt":1}},"updated":"ISO"}
```
`.agent-state/history.jsonl`: one JSON line per event (`assign`, `report`, `verdict`, `lead_fix`, `decision`).

## 8. Definition of done

MVP: `docs/reports/release_checklist.md` MVP section checked. v1: `docs/03_V1_GOALS.md` §6 (release_checklist
§v1, FINAL_V1 PASS). Every non-verifiable item is logged in `CLAUDE_CODE_TODO.md`.

## 9. Wiki (as-built knowledge)

`wiki/` records how the code works now, why, and what bit us; `docs/` stays the spec. Format and procedures:
the `wiki` skill (source `C:/dev/_hub/shared/skills/wiki/SKILL.md`). `wiki/` is its own local git repo (no remote,
ignored by this repo): it exists only in the main checkout `C:/dev/ShortsHunter/wiki/`, never in a worktree — read
and edit it there by absolute path.
- Lead: each assignment carries `wiki_refs` (≤3 pages from `wiki/index.md`); Agents may read those.
- Agent, after PASS: *update* operation on `C:/dev/ShortsHunter/wiki/` (pages + `index.md` + `log.md`, Evidence on
  every claim), `python C:/dev/_hub/tools/wiki_lint.py C:/dev/ShortsHunter` → 0 errors; after wiki PASS commit with
  `git -C C:/dev/ShortsHunter/wiki commit -am "<MODULE> · <title>"` (add new pages first).
- wiki-reviewer (fresh context) → `{"wiki_verdict":"PASS|FAIL","issues":[...]}`. FAIL → one fix round; second
  FAIL → Lead edits or drops. Merge the module branch only after wiki PASS.
- Fix rounds (FX/FY/...) get the same step; several may share one wiki update.
