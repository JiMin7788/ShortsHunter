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
- User-facing app strings: **English default** in `res/values/strings_<module>.xml`, Korean in `values-ko/`, and (wave 7+)
  `values-ja/`, `values-b+zh+Hans/`, `values-b+zh+Hant/` — rules + glossary in `docs/05_LOCALIZATION.md`. iOS: String Catalog, same 5.
- Human-facing session summaries: Korean, 1-2 lines.

## Verification (local, authoritative since wave 4)

`bash tools/verify/local_verify.sh` (JDK 21 + Android SDK on this machine; Gradle test + assemble + lint). Green =
BUILD SUCCESSFUL, all tests pass, lint 0 errors, 0 Kotlin warnings. Agents run it in their own git worktree.

## Sandbox Handoff — `CLAUDE_CODE_TODO.md`

History: the MVP was built in a cloud sandbox without Gradle (`tools/verify/verify.sh`, now MVP-only — its pure tier
no longer compiles v1 tests). The local machine now verifies everything with `local_verify.sh`; what still needs a
phone, a Mac or an account goes to `CLAUDE_CODE_TODO.md`.
The moment you hit something the sandbox can't do (Gradle build, androidx compile, device/runtime check), append to `CLAUDE_CODE_TODO.md`:
`- [ ] <what> — <why sandbox couldn't> — <exact path / command>`

## Document Map

| Purpose | Doc |
|---|---|
| Product rules (P1-P4), scope, decisions | `docs/00_PROJECT_OVERVIEW.md` |
| v1 goals G1-G7, parity matrix, features, waves, loop rule | `docs/03_V1_GOALS.md` |
| Design system (tokens, components, overlay, icon, audit) | `docs/04_DESIGN_SYSTEM.md` |
| Localization (locales, rules, glossary, audit) | `docs/05_LOCALIZATION.md` |
| Alarm sound assets + behaviour (swap guide) | `docs/06_SOUND.md` |
| Architecture, threading, contracts, file ownership | `docs/01_SYSTEM_ARCHITECTURE.md` |
| Loop, report/verdict formats, waves | `docs/02_DEVELOPMENT_WORKFLOW.md` |
| Role guides | `docs/review/{LEAD,AGENT,REVIEWER}_GUIDE.md` |
| Module specs | `docs/modules/M01_*.md` – `M10_*.md` (MVP), `M12`–`M18` + `FIX1_FINAL_V1.md`, `FIX2_RUNTIME.md`, `FIX3_FINAL_V1_2.md`, `FIX6_PIP.md`, `FIX7_MEDLEY.md`, `FIX8_ADS.md` (v1; M11 = Lead wave-4 work, recorded in history, no spec) |
| Release docs (policies, listings, declaration, runtime plan) | `docs/release/` |
| Emulator harness (fake target apps) | `tools/runtime/README.md` |
| Templates | `docs/reports/AGENT_REPORT_TEMPLATE.md`, `docs/review/REVIEW_TEMPLATE.md` |
| Done checks (MVP + v1) | `docs/reports/release_checklist.md` |
| Sandbox-blocked handoff | `CLAUDE_CODE_TODO.md` |
| As-built knowledge — how it works now, why, pitfalls (index first) | `wiki/index.md` (format: `wiki` skill) |

## Hard Rules (auto-FAIL)

P1 on-device detection (screen info / stats / settings never leave the device, no analytics, our code makes no network calls; only the AdMob + UMP SDKs use the network, D16) / P2 read screen structure only to classify Shorts/Reels, never store screen text outside debug dump mode / P3 never perform UI actions on other apps (no `performAction`, no gestures, no global actions) / P4 calls and screen-off always win (alert stops). Shared contracts (`alert/AlertContracts.kt`, `detect/UiNode.kt`, `detect/TargetApps.kt`) are Lead-owned: agents never edit them.

## Loop (one line)

`Lead assigns module → Agent implements from its spec only (own worktree) + runs local_verify.sh + writes report → Reviewer compares spec vs code vs report (design/l10n/parity included), returns JSON verdict → PASS: Agent updates `wiki/`, wiki-reviewer checks it, merge, next / FAIL: re-issue with issues / 3 FAILs: Lead rewrites the spec and restarts (v1; halt for human only for P1-P4/D1-D7 changes or phone-only steps)`

## Done

MVP: `release_checklist.md` MVP section checked → `phase: "mvp_done"` (reached 2026-10-21).
v1: `release_checklist.md` §v1 checked (G1-G7, FINAL_V1 PASS) → `phase: "v1_done"`.
