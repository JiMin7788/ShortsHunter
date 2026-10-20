# M18 — Localization (ja, zh-Hans, zh-Hant) + release docs v1

Wave 7. Goals: G3, G7, G2 (copy consistency). Binding: `docs/05_LOCALIZATION.md` (glossary, voice, limits).

## Owned files
- `res/values-ja/**`, `res/values-b+zh+Hans/**`, `res/values-b+zh+Hant/**` — one file per default string file
  (`strings.xml`, `strings_onboarding.xml`, `strings_home.xml`, `strings_settings.xml`, `strings_stats.xml`,
  `strings_overlay.xml`, `strings_components.xml`, and any other `strings_*.xml` present in `values/`)
- `docs/release/**`

## Inputs (read-only)
All `res/values/` (en, source of truth) and `res/values-ko/` (original product intent) string files; Android UI code
for context (what each string is for); `ios/Resources/Localizable.xcstrings` (keep shared concepts worded the same);
module reports M12-M17 ("Runtime plan rows" sections); `docs/00`, `03`.

## 1. Translations
Translate every translatable key into ja, zh-Hans, zh-Hant following 05 §3-§5 (voice, plurals with `other`,
glossary, CJK overlay limits title ≤ 16 / body ≤ 24 chars). The accessibility disclosure must be complete and
faithful (Play policy). Use the platform's own terms for Android settings (ja ユーザー補助, zh 无障碍 / 無障礙,
身体活動 / 身体活动 / 體能活動, 電池の最適化 / 电池优化 / 電池最佳化).

## 2. Release docs v1 (`docs/release/`)
- Privacy policy: update `privacy_policy_en.md` / `_ko.md` for v1 (stats counters on device only — what, why, 90-day
  retention, deleted with the app; free time; TikTok detection uses only the open app's package name; iOS uses Apple
  Screen Time with opaque tokens) and add `_ja.md`, `_zh-Hans.md`, `_zh-Hant.md`.
- Store listing: `play_listing_draft.md` → one section per locale (title ≤ 30, short description ≤ 80, full
  description ≤ 4000, keywords), plus an App Store listing section (name ≤ 30, subtitle ≤ 30, keywords ≤ 100) in 5
  locales.
- `accessibility_declaration.md`: v1 (TikTok, en text of the in-app disclosure matching `strings_onboarding.xml`).
- Data safety: still "no data collected/shared" — explain why stats don't count (on-device only, never transmitted).
- `runtime_test_plan.md`: add §v1 with every runtime row from the M12-M17 reports (TikTok, free time, stats,
  streak, preview, language switch, dark mode, icon, GoneFilter chat-head case, onboarding TikTok disclosure, iOS
  device checks referencing `CLAUDE_CODE_TODO.md`).

## Acceptance criteria
- AC1 `python tools/verify/l10n_check.py --strict-identical` → 0 errors (all 4 locales).
- AC2 `lintDebug` 0 errors (MissingTranslation, ExtraTranslation, StringFormat*, MissingQuantity, Typos).
- AC3 Glossary audit: each glossary term column grepped, no conflicting variants (report lists counts).
- AC4 Overlay length limits respected in ja/zh (report lists the longest overlay strings per locale).
- AC5 Release docs per §2 exist and agree with the app (spot-check 10 claims against code).
- AC6 `local_verify.sh` green.
