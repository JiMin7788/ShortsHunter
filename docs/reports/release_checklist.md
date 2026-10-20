# Release checklist

## MVP (sandbox-verifiable) — all checked → phase `mvp_done`
- [x] M02-M10 verdict PASS (`docs/reports/M0X_verdict.json`)
- [x] `tools/verify/verify.sh all` green on the full tree (pure tests + android compile)
- [x] No INTERNET permission; no `performAction`/`dispatchGesture`/`performGlobalAction` in source (grep)
- [x] Contracts unchanged since wave start (or changes recorded in history)
- [x] Every androidx/kotlinx file listed in CLAUDE_CODE_TODO "build + test"
- [x] Final independent review (whole-tree) has no blocker/major issues

Sandbox evidence: 100/100 unit tests on real JUnit 4.13.2, android tier compiled vs API 35, androidx/kotlinx non-Compose files compiled against stubs (FINAL review), Compose reviewed line by line.

## Local (Claude Code / human) — tracked in CLAUDE_CODE_TODO.md
- [ ] `./gradlew testDebugUnitTest assembleDebug` green
- [ ] Marker IDs confirmed from real dumps (M02 PROVISIONAL removed)
- [ ] Runtime plan `docs/release/runtime_test_plan.md` executed on the user's phone

## Play release (stage 6)
- [ ] Developer account, privacy policy hosted, accessibility declaration submitted, closed test run
