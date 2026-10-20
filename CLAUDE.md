# CLAUDE.md — ShortsHunter

Behavioral guidelines + project entry point. Read once per session, not re-explained.

## Session Start

1. Read `.agent-state/state.json` (create from `.agent-state/state.template.json` if missing). History: `.agent-state/history.jsonl` (append-only); tail the last line only when needed.
2. Summarize `phase` + `current_wave` + last history line to the human in 1-2 lines (Korean). Do not re-explain the project.
3. Proceed per role (Lead / Agent / Reviewer) — see `docs/02_DEVELOPMENT_WORKFLOW.md`.

## Behavioral Guidelines (bias toward caution over speed)

1. **Think before coding** — state assumptions; if the spec is ambiguous, write the question in your Agent Report instead of guessing silently.
2. **Simplicity first** — minimum code that satisfies the spec. No speculative features or configurability.
3. **Surgical changes** — touch only files your module owns (see ownership table in `01_SYSTEM_ARCHITECTURE.md` §3).
4. **Goal-driven** — every acceptance criterion in your spec maps to a test or an explicit "runtime-only" note.

## Language Policy

- Code, comments, docs, specs, reports, verdicts: **English**.
- User-facing app strings (overlay, settings, onboarding): **Korean**, in the module's own `res/values/strings_<module>.xml`.
- Human-facing session summaries: Korean, 1-2 lines.

## Sandbox Handoff — `CLAUDE_CODE_TODO.md`

The cloud sandbox has no Gradle/Maven access. It CAN run `tools/verify/verify.sh` (bare kotlinc + android.jar API 35 + JUnit shim):
- pure tier = compiled + unit-tested here; android tier = compiled here; androidx/kotlinx files = UNVERIFIED.
The moment you hit something the sandbox can't do (Gradle build, androidx compile, device/runtime check), append to `CLAUDE_CODE_TODO.md`:
`- [ ] <what> — <why sandbox couldn't> — <exact path / command>`

## Document Map

| Purpose | Doc |
|---|---|
| Product rules (P1-P4), scope, decisions | `docs/00_PROJECT_OVERVIEW.md` |
| Architecture, threading, contracts, file ownership | `docs/01_SYSTEM_ARCHITECTURE.md` |
| Loop, report/verdict formats, waves | `docs/02_DEVELOPMENT_WORKFLOW.md` |
| Role guides | `docs/review/{LEAD,AGENT,REVIEWER}_GUIDE.md` |
| Module specs | `docs/modules/M01_*.md` – `M10_*.md` |
| Templates | `docs/reports/AGENT_REPORT_TEMPLATE.md`, `docs/review/REVIEW_TEMPLATE.md` |
| MVP done check | `docs/reports/release_checklist.md` |
| Sandbox-blocked handoff | `CLAUDE_CODE_TODO.md` |

## Hard Rules (auto-FAIL)

P1 on-device only (no network, no analytics) / P2 read screen structure only to classify Shorts/Reels, never store screen text outside debug dump mode / P3 never perform UI actions on other apps (no `performAction`, no gestures, no global actions) / P4 calls and screen-off always win (alert stops). Shared contracts (`alert/AlertContracts.kt`, `detect/UiNode.kt`) are Lead-owned: agents never edit them.

## Loop (one line)

`Lead assigns module → Agent implements from its M0X spec only + runs verify.sh + writes report → Reviewer compares spec vs code vs report, returns JSON verdict → PASS: next / FAIL: re-issue with issues / 3 FAILs: NEEDS_LEAD_REDESIGN, halt for human`

## Done

All items in `docs/reports/release_checklist.md` (MVP section) checked → `phase: "mvp_done"`.
