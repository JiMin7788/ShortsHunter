# 05 — Localization

## 1. Locales

| Locale | Android resource dir | iOS (String Catalog) | Notes |
|---|---|---|---|
| English (default) | `values/` | `en` (development language) | Source of truth for keys |
| Korean | `values-ko/` | `ko` | Original product copy |
| Japanese | `values-ja/` | `ja` | |
| Chinese, Simplified | `values-b+zh+Hans/` | `zh-Hans` | Resolves zh-CN, zh-SG |
| Chinese, Traditional | `values-b+zh+Hant/` | `zh-Hant` | Resolves zh-TW, zh-HK, zh-MO |

`res/xml/locales_config.xml` lists exactly these five (Android 13+ per-app language). Settings shows a
"Language" row on API 33+ only, opening `Settings.ACTION_APP_LOCALE_SETTINGS` (design = function, G2).

## 2. File layout and ownership

- Each module keeps its strings in `strings_<module>.xml`. The same file name exists in every locale dir; the
  module that owns the default file owns `values/` + `values-ko/`, M18 owns `values-ja/` and the two zh dirs
  (01 §3).
- `translatable="false"` for strings that never change (`app_name`, pure format strings like `%1$02d:%2$02d`,
  `−`, `+`). They live only in `values/`.
- Waves 5-6: every new or changed string is added to `values/` (en) **and** `values-ko/` in the same change.
  Wave 7 (M18) adds ja / zh-Hans / zh-Hant for all files. Lint `MissingTranslation` is an error, so a missing
  ko string fails the build.

## 3. Formatting rules

- Positional args only (`%1$d`, `%2$s`); the same args in every locale.
- Counts that can be 1 use `<plurals>` (`quantity="one"` + `"other"` in en; `"other"` only in ko/ja/zh). Read them
  with `pluralStringResource` (Compose) or `resources.getQuantityString` (Views).
- Durations: format with the shared helper in `ui/components` (`formatDuration(ms)` → string resources
  `duration_hm` / `duration_m`), never by string concatenation.
- Dates in the emergency log: `DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)` with the current locale
  (no fixed `yyyy-MM-dd` pattern). Weekday labels in charts: `DayOfWeek.getDisplayName(TextStyle.NARROW, locale)`.
- No string concatenation to build sentences; no text in images.
- Overlay limits (small card over another app): title ≤ 30 chars (en) / ≤ 16 chars (CJK), body ≤ 45 / ≤ 24.

## 4. Voice

Friendly, direct, second person, short sentences; light playful shaming in alerts, warm praise in stats.
Korean: 해요체. Japanese: です/ます調, casual-friendly (not keigo-heavy). Chinese: 你 (not 您), concise.
The accessibility disclosure (`onb_a11y_*`, `a11y_service_description`) is a Play-policy prominent disclosure:
translate every statement faithfully, never drop or soften one.

## 5. Glossary (binding)

| Concept | en | ko | ja | zh-Hans | zh-Hant |
|---|---|---|---|---|---|
| App name | ShortsHunter | ShortsHunter | ShortsHunter | ShortsHunter | ShortsHunter |
| YouTube Shorts | Shorts | 쇼츠 | ショート | Shorts | Shorts |
| Instagram Reels | Reels | 릴스 | リール | Reels | Reels |
| TikTok | TikTok | TikTok | TikTok | TikTok（抖音） | TikTok |
| short-form video | short-form video | 숏폼 | ショート動画 | 短视频 | 短影音 |
| session (Shorts/Reels/TikTok opened once) | short-form session | 숏폼 시청 | ショート動画の視聴 | 短视频观看 | 短影音觀看 |
| warning | warning | 경고 | 警告 | 警告 | 警告 |
| siren | siren | 사이렌 | サイレン | 警报 | 警報 |
| steps | steps | 걸음 | 歩 | 步 | 步 |
| steps to unlock | steps to unlock | 해제 걸음 수 | 解除に必要な歩数 | 解锁所需步数 | 解鎖所需步數 |
| emergency unlock | emergency unlock | 긴급 해제 | 緊急解除 | 紧急解锁 | 緊急解鎖 |
| Sleep mode / bedtime | Sleep mode / bedtime | 취침 모드 / 취침 시간 | おやすみモード / 就寝時間 | 睡眠模式 / 就寝时间 | 睡眠模式 / 就寢時間 |
| free time (daily allowance) | free time | 자유 시간 | フリータイム | 自由时间 | 自由時間 |
| resisted (left during warning) | resisted | 참았어요 | 我慢できた | 忍住了 | 忍住了 |
| days resisted (iOS only: days closed after the warning) | days resisted | 참은 날 | 我慢できた日数 | 忍住了的天数 | 忍住了的天數 |
| strict mode (30 min after an emergency unlock) | strict mode | 엄격 모드 | 厳格モード | 严格模式 | 嚴格模式 |
| shield (iOS block screen) | shield | 차단 | ブロック | 屏蔽 | 封鎖 |
| streak | streak | 연속 기록 | 連続記録 | 连续天数 | 連續天數 |
| watch time | watch time | 시청 시간 | 視聴時間 | 观看时长 | 觀看時間 |
| Stats | Stats | 통계 | 統計 | 统计 | 統計 |
| Settings | Settings | 설정 | 設定 | 设置 | 設定 |
| setup (onboarding) | setup | 온보딩 | セットアップ | 设置向导 | 設定精靈 |
| accessibility service | accessibility service | 접근성 서비스 | ユーザー補助サービス | 无障碍服务 | 無障礙服務 |
| Physical activity permission | Physical activity permission | 신체 활동 권한 | 身体活動の権限 | 身体活动权限 | 體能活動權限 |
| battery optimization | battery optimization | 배터리 최적화 | 電池の最適化 | 电池优化 | 電池最佳化 |
| Screen Time (iOS) | Screen Time | 스크린 타임 | スクリーンタイム | 屏幕使用时间 | 螢幕使用時間 |

## 6. Audit (M18 report + FINAL_V1)

Automated: `python tools/verify/l10n_check.py` (missing/extra keys, placeholders, plural quantities, untranslated
heuristic; `--strict-identical` in FINAL_V1).

1. `lintDebug`: 0 `MissingTranslation`, `ExtraTranslation`, `StringFormatMatches`, `StringFormatInvalid`,
   `MissingQuantity`, `UnusedQuantity`, `Typos` errors.
2. Script check: every key in `values/` exists in all 4 other locale dirs (except `translatable="false"`), and every
   placeholder set matches per key.
3. Glossary terms used consistently (grep each column).
4. iOS `Localizable.xcstrings`: every key has `en, ko, ja, zh-Hans, zh-Hant` with state `translated`.
5. Release docs (`docs/release/`) exist for all 5 locales where user-facing (privacy policy, store listing).
