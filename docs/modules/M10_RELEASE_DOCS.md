# M10 — Release preparation documents (docs only)

## Owned files
`docs/release/**` only.

## Deliverables
1. `privacy_policy_ko.md` + `privacy_policy_en.md` — data handled: screen structure (accessibility) processed on-device only for detection; step events on-device; settings/emergency log stored locally; no collection, no sharing, no network (P1); debug dump mode disclosure; contact placeholder `<CONTACT_EMAIL>`; effective date placeholder.
2. `accessibility_declaration.md` — draft answers for the Play Console accessibility-API declaration and the in-app prominent disclosure text (must match M09 step 2 meaning). State `isAccessibilityTool` is NOT claimed. Include the core-functionality justification.
3. `play_listing_draft.md` — short/long description (KO), category, content rating notes, data safety form answers.
4. `runtime_test_plan.md` — stage-5 manual plan: false-positive matrix (YouTube home/feed shelf/search/regular video/Shorts tab/Shorts from feed/comments sheet/PiP; Instagram feed/stories/reels tab/reel in DM/explore), exceptions E1-E6, battery check (24 h, Samsung Device care), Samsung battery optimization, known bypasses list (screen off, revoke step permission, disable service, uninstall), pass criteria.
5. `closed_testing.md` — steps for developer account + closed test. **Look up the CURRENT Google Play requirements** (personal-account closed-testing tester count/duration, accessibility API policy) with web search and cite sources with access date; do not rely on memory.

## Acceptance criteria
- AC1 All five files exist, consistent with 00_PROJECT_OVERVIEW (P1-P4, E1-E6).
- AC2 Policy claims match the code design (no INTERNET permission, local DataStore only).
- AC3 Current Play rules sourced with links + access date.
- AC4 No legal advice claims; placeholders clearly marked.
