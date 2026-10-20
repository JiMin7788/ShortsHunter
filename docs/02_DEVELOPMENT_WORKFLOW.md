# 02 — Development Workflow

## 1. Roles

| Role | Does | Never |
|---|---|---|
| Lead | Owns contracts + docs, assigns modules per wave, runs integration verify, updates state | Implements module code (except M01/contracts/fixes listed in history) |
| Agent | Implements ONE module from its spec, writes tests, runs `verify.sh`, writes report | Edits files outside its ownership row; reads other module specs |
| Reviewer | Independent: reads spec + report + the module's files, re-runs verify, returns JSON verdict | Edits code; writes prose |

## 2. Loop per module

```
implement → test (verify.sh) → check (self-check vs acceptance criteria) → review (Reviewer JSON)
   PASS  → module done, Lead advances
   FAIL  → Lead re-issues with issues[] (same Agent context if possible); attempt += 1
   attempt == 3 and FAIL → NEEDS_LEAD_REDESIGN → halt that module, Lead reports to human
```

## 3. Waves (parallelism)

| Wave | Modules (parallel) | Depends on |
|---|---|---|
| 0 | M01 skeleton + contracts + tooling (Lead) | — |
| 1 | M02, M03, M04, M05, M06, M10 | contracts |
| 2 | M07, M08, M09 | wave 1 PASS |
| 3 | Lead integration verify + final independent review + release checklist | wave 2 PASS |

Modules in one wave only touch disjoint files, so they run concurrently without merges.

## 4. Verification commands

```
VERIFY_OUT=/tmp/sh-verify-<MODULE> tools/verify/verify.sh all
```
Always set a module-unique `VERIFY_OUT` (parallel agents). A compile error in a file you don't own → do not fix;
report it under `blocked_by`. Real build: `./gradlew testDebugUnitTest assembleDebug` (local only → CLAUDE_CODE_TODO).

## 5. Agent Report (write to `docs/reports/<MODULE>_report.md`)

Use `docs/reports/AGENT_REPORT_TEMPLATE.md`. Mandatory: files changed, criteria → evidence map,
verify output summary (pass/fail counts, tiers), unverified items, open questions, contract_change_request.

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

## 7. State

`.agent-state/state.json`:
```json
{"phase":"wave1","current_wave":1,"modules":{"M02":{"status":"in_progress|review|pass|fail|redesign","attempt":1}},"updated":"ISO"}
```
`.agent-state/history.jsonl`: one JSON line per event (`assign`, `report`, `verdict`, `lead_fix`, `decision`).

## 8. Definition of done

`docs/reports/release_checklist.md` MVP section fully checked (sandbox-verifiable items) and every
non-verifiable item logged in `CLAUDE_CODE_TODO.md`.
