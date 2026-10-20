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
- [x] `./gradlew testDebugUnitTest assembleDebug` green (2026-10-21, 100/100)
- [ ] Marker IDs confirmed from real dumps (M02 PROVISIONAL removed)
- [ ] Runtime plan `docs/release/runtime_test_plan.md` executed on the user's phone

## Play release (stage 6)
- [ ] Developer account, privacy policy hosted, accessibility declaration submitted, closed test run

## v1 (03_V1_GOALS.md) — all checked → phase `v1_done`
- [ ] G1 parity: every "v1" row of 03 §2 implemented; module verdicts M12-M18 PASS
- [ ] G2 design ⇄ function: 04 §8 audit clean in FINAL_V1
- [ ] G3 localization: lint 0 MissingTranslation/ExtraTranslation/StringFormat*/MissingQuantity; 05 §6 audit clean (Android + iOS)
- [ ] G4 iOS: M15 PASS; core tests run (or logged UNVERIFIED with exact Mac steps)
- [ ] G5 `tools/verify/local_verify.sh` on `main`: BUILD SUCCESSFUL, all tests pass, lint 0 errors, 0 Kotlin warnings
- [ ] G6 P1-P4 grep + review clean on the whole tree (Android + iOS)
- [ ] G7 targetSdk 36; release docs v1 (privacy policy, listing, accessibility declaration, runtime plan §v1) in 5 languages
- [ ] FINAL_V1 verdict PASS with no blocker/major
