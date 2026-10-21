# M18 Agent Report — attempt 1 (+ 1b follow-up, review minors, FIX1 FX5, FIX2 FY4/FY5, FIX3 FZ4)

Branch: `wave7/M18` · Goals served: G3 (localization 100 %, glossary), G7 (release docs v1 in 5 languages),
G2 (copy consistency: in-app disclosure = declaration, store copy = app behavior)


## FIX3 (FZ4) — branch `fix3/FZ4`
Source: `FINAL_V1_B2_verdict.json` issues 4, 5; `FINAL_V1_C2_verdict.json` issue 4.
- Runtime plan copy brought in line with the code:
  - M12-R2: the time picker is the M3 clock dialog in brand colors.
  - iOS-5: `walk_done_body` / `home_state_granted` copy.
  - FIX1-6: empty days show "0m" (`stats_chart_value_m`).
  - FIX1-7: shield button "Close" (`shield_close`) plus `shield_subtitle_open_app`.
  - New FIX1-19: iOS "Days resisted" tile + caption, counting days that ended after a warning without the shield [B8].
- Shared key `home_hero_off_title` ko: one wording on both platforms, **보호가 꺼져 있어요** (해요체 voice, a sentence like
  the en "Protection is off", same as the iOS sibling 보호 중이에요). Android values-ko changed from 보호 꺼짐 (Lead
  re-assignment); the iOS catalog already had it, so no change there.
- Play "Make it yours" Sleep-mode line (5 locales) = `settings_sleep_caption`: "just a vibration and a bedtime card, no
  siren" / 진동과 취침 시간 카드만 / バイブレーションと就寝時間のカードだけ / 只有振动和就寝时间卡片 / 只有震動和就寢時間卡片.
- L-Z1 (warning color #B35C00): no doc in `docs/release/` quotes #E68A00, so nothing to change.

Verify (FZ4, after `git merge main`): l10n 162 keys 0 errors · release docs check 0 findings · unit tests 397/397 ·
lint 0 errors / 7 warnings · Kotlin warnings 0 · BUILD SUCCESSFUL.

## FIX2 (FY5) — branch `fix2/FY5`: disclosure for the window list
Source: `FY1_verdict.json` issue 3. With `flagRetrieveInteractiveWindows` (FY1) the service lists every on-screen
window and reads each app window's package (split screen, PiP), so "which app is open" understated it. The Lead
re-assigned the en/ko of the three keys to M18 for this change.

- Strings, 5 locales, reviewer wording adapted. Every other disclosure statement is verbatim (`onb_a11y_why`,
  `onb_a11y_not_stored`, `onb_a11y_no_actions`, consent hint, debug-dump line):
  - `a11y_service_description`: "…and which apps are on screen (for example TikTok, or a video in picture-in-picture)…"
  - `onb_a11y_read`: "…For other apps, including TikTok, only which apps are on screen (and whether one is in
    picture-in-picture) is used."
  - `onb_a11y_other_apps`: "• Which other apps are on screen (for example after you switch apps, or when a video
    shrinks to picture-in-picture) is used only to know that you've "left the short-form video"."
  - Android's own PiP term per locale: ko PIP 모드, ja ピクチャー イン ピクチャー, zh-Hans 画中画, zh-Hant 子母畫面.
  - zh-Hans keeps "TikTok（抖音）" without nested parentheses.
- `accessibility_declaration.md`:
  - §2 justification: TikTok uses only the package name of the windows on screen.
  - D4 paragraph uses the reviewer's sentence: the service lists the on-screen windows; for other apps only each
    window's type, PiP flag and package name, never content.
  - Window-list paragraph: non-PiP target windows are classified; PiP = left, freeform / pop-up = watching (L-R1 after
    the FY1 review); same-app dialogs keep; the disclosure was widened.
  - §3 "collect" answer: the window list (type, PiP flag, package name).
  - §4 regenerated (85/85 verbatim); service-description note updated.
  - Video shot list step 6 now says "which apps are on screen" and adds a PiP Home press.
- `privacy_policy_*` (5): the row is now "Package names of the apps on screen (the app in front, split-screen and
  picture-in-picture windows) and of your current keyboard". Its purpose adds "a video shrunk to picture-in-picture"
  as a "left" signal. The Android Accessibility permission row says "which apps are on screen".
- Also synced so no doc contradicts the app:
  - Play full-description privacy bullet (5 locales)
  - the Data-safety rationale line
  - runtime plan M17-R10 expected copy
  - Grep for "which app is open" / "app in front" and the ko/ja/zh equivalents in `docs/release/` → 0 hits.
- iOS: nothing to change (Screen Time, no window reading).

Verify (FY5):
```
== l10n: 162 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings
== release docs check: 0 findings   (disclosure 85/85, glossary 0 variants, listing limits OK)
== unit tests: 369/369 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 15s
```
Note: `flagRetrieveInteractiveWindows` itself arrives with FY1 (not in this branch). The widened texts are accurate
both before and after that merge, since they cover the narrower pre-FY1 behavior too.

## FIX2 (FY4) — branch `fix2/FY4` (from `main` with FX1-FX5, FY2, FY3 merged)
Source: `docs/modules/FIX2_RUNTIME.md` (FY4), `docs/modules/FIX1_FINAL_V1.md`, `docs/reports/RUNTIME_EMULATOR_report.md` O4,
the FX1-FX4 / FY1-FY3 reports.

### 1. Re-review of every string key added or changed since the M18 merge (`252ed88`)
- **Android** (`git diff 252ed88 -- app/src/main/res`, 9 new + 4 changed keys × ko/ja/zh-Hans/zh-Hant):
  - new: `components_time_cancel`, `components_time_ok`, `home_problem_sensor_label`, `home_problem_sensor_value`,
    `overlay_steps_no_sensor_body`, `settings_preview_in_call`, `settings_emergency_caption` (plural),
    `stats_chart_value_m`, `stats_chart_value_hm`
  - changed: `onb_a11y_debug_dump`, `settings_sleep_caption`, `settings_debug_dump_caption`
  - All meanings are faithful. Glossary terms are right (歩数センサー / 计步传感器 / 計步感應器, 厳格モード / 严格模式 / 嚴格模式,
    就寝時間のカード / 就寝时间卡片 / 就寢時間卡片). The problem-card pattern matches the existing cards ("未許可 — …" →
    "非搭載 — …").
  - Overlay `overlay_steps_no_sensor_body` is within the CJK limit: ja 21, zh 14, ko 19 of 24.
  - One fix: ja `components_time_ok` 決定 → **OK** (Android's own dialog label, as in the M3 picker).
- **iOS** (`git diff 252ed88 -- ios/Resources`, 36 keys new or changed by FX4 and the Lead; 17 old keys removed or
  renamed):
  - Shared-concept keys equal Android (`home_streak_*`, `home_tile_emergency_today`, `onb_skip`, `settings_off`,
    `settings_rerun_onboarding`, `settings_section_*`, `settings_version %@`, `stats_streak_*`, `stats_tile_*`,
    `settings_emergency_today`, `settings_language`).
  - iOS-only keys use ブロック / 屏蔽 / 封鎖 and Apple zh-TW words (App, 點一下), as accepted in M18.
  - Fixes:
    - ja `home_state_granted`: "最大%lld分使うと再びブロックされます" read as "using N min re-blocks you". Now
      "解除中：最大%lld分まで使えます。その後またブロックされます" (= en "up to N min of use, then the shield returns").
    - `stats_tile_limits`: ja 上限に到達 → **上限到達回数**, zh-Hans 达到上限 → **达到上限次数**, zh-Hant 達到上限 →
      **達到上限次數**. This matches the other count tiles (サイレン回数 / 警报次数 / 警報次數).
    - ko `stats_empty_ios`: 참은 기록 → **참은 날** (see the decision below).
- **Decision: the iOS-only concept "days resisted"** = ko **참은 날**, ja **我慢できた日数**, zh-Hans **忍住了的天数**, zh-Hant
  **忍住了的天數**. Each is built on the glossary "resisted" term (참았어요 / 我慢できた / 忍住了) plus "day(s)". It is used
  consistently in `stats_tile_resisted_days`, `stats_resisted_caption_ios` and `stats_empty_ios` in all four locales.
  Proposal for the Lead (05 §5 is Lead-owned): add a row "days resisted (iOS) | Days resisted | 참은 날 | 我慢できた日数 |
  忍住了的天数 | 忍住了的天數".
- en untouched; no en key looked wrong.

### 2. Release docs
- `accessibility_declaration.md` §4 regenerated from the resources: the new `onb_a11y_debug_dump` (on-screen text +
  debug log, FX3) in 5 locales; check 85/85 verbatim.
- §2 gains a "Window list (FIX2, FY1)" paragraph:
  - `flagRetrieveInteractiveWindows` lets the service read `getWindows()`, looking only at type, package and PiP state.
  - View structure is read only for full-screen windows of enabled targets.
  - PiP = left; a same-app dialog = stays.
  - Nothing is stored or sent.
  - The Play answer in §3 lists the window list as processed transiently on-device.
  - The in-app disclosure text is unchanged: "what it reads" and "switched to another app" already cover it.
  - FY1 itself is not in this branch yet; the paragraph describes its merged behavior (FY1 report, L-R1..L-R3).
- `runtime_test_plan.md`:
  - O4: O1 lists only non-targets; a new **O1b** makes the TikTok family a **Yes** row (whole app, D9). The §5 bypass
    line says TikTok is a target, not a bypass.
  - E6b: exact no-sensor copy (`overlay_steps_no_sensor_body`, `home_problem_sensor_*`).
  - FIX1-3: covers both restore paths (service connect, FX1; app launch, FX3).
  - New FIX1-8..18 from the FX1-FX4 reports: strict seed after reconnect [A11], cold-start emergency count [A16],
    VoIP call [A7], free time across midnight [A4], settings-loaded gate [A6], preview during a call [A9], flash while
    walking [A5], TalkBack sliders [A10], sleep and debug-dump captions [B10, C8], iOS walk total [B9], iOS fresh
    install (empty Stats, 4 tiles, Run setup again, Skip / caption / progress) [B4, B6, B11].
  - New §v1.9 **FIX2** with FIX2-1..8:
    - FY1: PiP, same-app dialog (plus the open full-screen-sheet case), reconnect, window-list regression incl. split
      screen
    - FY2: sliders, phrase line breaking, M3 time picker
    - FY3: onboarding progress bar
  - Pass criteria moved to §v1.10, with the PiP / dialog rows and the new iOS rows added.

### Verify (FY4)
```
== l10n: 162 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings
== release docs check: 0 findings   (glossary: 0 variants, 0 wrong-script characters; disclosure 85/85; overlay OK)
== unit tests: 369/369 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 28s
iOS catalogs: valid JSON, 123 + 2 keys × en/ko/ja/zh-Hans/zh-Hant, all units translated, placeholders = en,
  zh number spacing / ja Latin spacing clean; en unchanged; the only ko change is stats_empty_ios (re-assigned).
```

## FIX1 (FX5) — branch `fix1/FX5`, `docs/release/**` only
Source: `docs/modules/FIX1_FINAL_V1.md` (FX5, L-C1), `docs/reports/FINAL_V1_C_verdict.json` C1, C10, C11.

| Issue | Fix |
|---|---|
| C1 (major) App Store free-time copy | All 5 App Store "Good to know" blocks now state the in-app rule, reusing `settings_free_time_next_day` from `ios/Resources/Localizable.xcstrings` per locale: changes start the next day because Screen Time can't tell how much free time is used; they apply right away only if the apps have been locked since the day started and haven't been used (R3, `LockStateMachine.unusedStandingShield`). The old "right away if you haven't used the apps yet today" is gone |
| C1 (minor note) Motion denied | The 5 Motion lines add the new-day case, worded like the in-app `onb_motion_skip_warning`: "(or until a new day, if you have free time)" / "(자유 시간이 있다면 다음 날에도 풀려요)" / "（フリータイムを設定している場合は翌日にも解除されます）" / "（如设有自由时间，第二天也会解除）" / "（如設有自由時間，隔天也會解除）". zh-Hant 無法計步 → 無法計算步數 (as `motion_denied_title`) |
| C10 Data-safety basis | §5 row and the pre-release check now list the merged-manifest permissions as found in a build (`app/build/intermediates/merged_manifest/debug/.../AndroidManifest.xml`): `VIBRATE`, `ACTIVITY_RECOGNITION`, plus androidx.core's `com.shortshunter.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. That permission is declared and used by the library with `protectionLevel="signature"` so only this app can reach its own non-exported runtime receivers; it is not a user permission and grants no data access. Anything else in `aapt dump permissions`, above all `INTERNET`, invalidates the answers |
| C11 runtime plan strings | F1 → "Caught you watching Shorts!" (`overlay_warning_title`); §5 → "Protection is off" (`home_hero_off_title`). The only remaining Korean text is in M17-R8/R9, which deliberately test the Korean locale (language row "한국어", ko date format) |
| New §v1 rows | New §v1.8 "FIX1" (pass criteria moved to §v1.9). FIX1-1 screen lock None + target content while the screen is off → no alert [A3]. FIX1-2 emergency unlock → screen off/on → Shorts again → strict siren inside the window, normal flow after it [A1, L-A1]. FIX1-3 force stop during a siren / the preview / an overlap → alarm volume restored on the next service connect or app start [A2, A8, L-A2]. FIX1-4 device without a step detector → Home card, onboarding line, `overlay_steps_no_sensor_body` [B1, L-B1]. FIX1-5 Settings strict-mode caption `settings_emergency_caption` [B3, L-B3]. FIX1-6 Stats per-day values above the bars [B7, L-B7]. FIX1-7 iOS notifications-off Home card + shield subtitle [B2]. E6b points to FIX1-4. FIX1-1 and FIX1-3 are added to the blocking P4/D6 pass criteria, FIX1-7 to the iOS gate |

The rows name string keys rather than quoting copy, because FX1-FX4 are still writing the new strings; after they
merge, M18 re-reviews the ja/zh wording of every new key (FIX1 plan).

Verify (FX5):
```
== release docs check: 0 findings   (App Store descriptions ko 1033 / en 1902 / ja 1052 / zh-Hans 826 / zh-Hant 854 of 4000)
== l10n: 153 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings
```
No Kotlin, resource or catalog file was touched, so `local_verify.sh` is unaffected by FX5.

## Review minors (verdict attempt 1: PASS with 14 minors, all fixed)
| # | Fix |
|---|---|
| 1 | ko policy: "차단를 풀기" → "차단을 풀기" (no other particle slip from the 1b term swap: the rest are 차단되고 / 차단이 / 차단돼요) |
| 2 | All 5 policies, iOS table. Picker row: "the apps (or categories / websites) you pick". Statistics row: the iOS counters (limits reached, times resisted, sirens, steps walked, emergency unlocks — **no watch time**), the three streak numbers (`StatsHistory.trackingSince`, `lastBadDay`, `bestFinishedStreak`) and the actual purposes. This replaces "same counters as on Android" |
| 3 | App Store "Good to know" in 5 locales: added the loud-siren line (walking screen, even in silent mode, careful in quiet places), with the reviewer's wording |
| 4 | zh-Hans Play copy: "试听：先体验 3 秒的警报和振动"; "支持 TikTok（抖音）：TikTok、TikTok Lite 整个应用都算作短视频" (no stacked parentheses) |
| 5 | `onb_done_body`: zh-Hans "你的记录会显示在统计中。", zh-Hant "你的紀錄會顯示在統計中。" |
| 6 | `onb_a11y_consent_hint` zh-Hans: "请在该页面中开启“ShortsHunter 检测”。" → `accessibility_declaration.md` §4.4 regenerated (85/85 verbatim) |
| 7 | iOS zh-Hans `onb_apps_body`: "自由时间和屏蔽会统一作用于所选的全部应用。" |
| 8 | zh-Hans policy: "为所选应用启用每日自由时间和屏蔽" |
| 9 | ja streak label, Android `home_streak_label` + iOS `stats_streak_caption`: "サイレンも緊急解除もなかった日の連続記録" (glossary 連続記録) |
| 10 | ja `onb_battery_title` + `onb_battery_status`: "電池の最適化から除外" |
| 11 | iOS ja `home_hero_on_body`: "選んだ%lld件をスクリーンタイムで見張っています" |
| 12 | iOS ja `onb_screentime_tokens`: "…と、1日の利用時間が終わったという合図だけです。" |
| 13 | zh-Hant App Store description (§2.5): half-width space around "App" throughout ("短影音 App", "本 App", "選擇 App"); script check: 0 tight CJK–App pairs left |
| 14 | Report tables (glossary counts incl. the iOS column, store-listing lengths) regenerated from the current `check_release_docs.py` output |

Verify after the minors:
```
== l10n: 153 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings
== unit tests: 286/286 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 4s
disclosure: 85 strings compared (5 locales), 0 mismatches
== release docs check: 0 findings
iOS catalog validation: OK   (JSON, 114 + 2 keys x 5 locales, all translated, placeholders = en, en/ko unchanged)
```

## Follow-up (attempt 1b, Lead re-assignments after `main` was merged: iOS app + "iOS (Mac required)")

### 1. Steps wording (old open question 1, privacy accuracy)
- `onb_activity_body` (Lead re-assigned the en + ko values to M18) said steps are "never stored", but D10 stats keep a
  daily steps-walked count on the device. New last paragraph, all 5 locales:
  - en: "Steps are counted only on your device. The app keeps just a daily count of the steps you walk to stop sirens
    (shown in Stats) and never sends it anywhere."
  - ko: "걸음은 기기 안에서만 세요. 사이렌을 끄려고 걸은 걸음 수만 하루 단위로 통계에 남고, 어디로도 전송하지 않아요."
  - ja / zh-Hans / zh-Hant: the same statement ("…1日ごとの合計（統計に表示）だけ…どこにも送信されることはありません" /
    "只会保留为停止警报而走的每日步数（显示在统计中），绝不会发送到任何地方" / "只會保留為了停止警報而走的每日步數（顯示在統計中），絕不會傳送到任何地方").
- Grep for other "not stored" claims (all 5 locales of `res/`, both iOS catalogs, `docs/release/`: stored / 저장 / 保存 /
  存储 / 儲存 / "never" / "stay"): the rest are true and unchanged. They cover screen content (`a11y_service_description`,
  `onb_a11y_not_stored`), "everything stays on this device" (`settings_offline`), and iOS "Steps are counted only on your
  iPhone and never sent anywhere" / "Steps stay on your iPhone" (no storage claim). The privacy policies already said
  "only the number of steps walked during sirens, added to today's statistics", so no doc change was needed for this claim.
  `accessibility_declaration.md` §4 does not contain `onb_activity_body`, and its 85 strings still match.

### 2. iOS String Catalogs: ja / zh-Hans / zh-Hant aligned (spec Q6; keys, en, ko untouched)
Rules applied:
- Identical en on both platforms → identical ja/zh wording. All 30 shared keys with the same en now equal Android
  (placeholders mapped `%1$d` ↔ `%lld`).
- Same concept → same words, as on Android and in 05 §5:
  - "watching": 見張る / 监测 / 監測 (was 見守る / 关注 / 關注)
  - permission: ja 権限 (was 許可)
  - siren card: サイレンカード / 警报卡片 / 警報卡片
  - walking screen: 歩行画面 / 步行页面 / 步行畫面
  - default: ja デフォルト (was 初期設定)
  - stats tiles (Sirens, Steps walked, Emergency unlocks): same as the Android tiles
  - "no analytics": 分析工具 (zh-Hant was the CN-style 數據)
- Typography as on Android: ja has a space between Latin words and kana/kanji ("ShortsHunter を", "iPhone の"); zh has
  no space around numbers ("还剩%lld步", "最近7天"); " · " separator as in the overlay.
- iOS-only shield concept: ブロック / 屏蔽 / 封鎖 (catalog terms kept, matching ko 차단). zh-Hant keeps Apple's platform
  words for generic UI ("App", "點一下", "打開"), the same way Android uses its own system terms. No shared key contains them.
- `docs/release` aligned to the same terms: the iOS rows of the ja/ko/zh privacy policies (シールド / 쉴드 / 防護罩 /
  锁定 → ブロック / 차단 / 封鎖 / 屏蔽) and the App Store descriptions (lock → shield / ブロック / 屏蔽 / 封鎖 / 차단;
  zh-Hant "App").

Changed keys: 58 keys, 122 values.
- `Localizable.xcstrings`:
  - shared with Android: `home_hero_off_title` (ja), `onb_intro_title` (ja), `overlay_emergency` (zh-Hans, zh-Hant),
    `overlay_sleep_body` (ja), `overlay_warning_title` (ja, zh-Hans, zh-Hant), `settings_emergency_empty` (zh-Hans,
    zh-Hant), `settings_section_about` (ja), `settings_unlock_steps_value` (zh-Hans, zh-Hant), `stats_week_header`
    (zh-Hans, zh-Hant), `overlay_siren_steps` (ja, zh-Hans, zh-Hant), `settings_emergency_today` (ja, zh-Hans, zh-Hant),
    `stats_streak_caption` (ja)
  - same en as an Android key under another name: `home_rerun_onboarding` (ja), `stats_best_streak` (ja),
    `stats_emergency` (ja, zh-Hans, zh-Hant), `stats_sirens` (ja, zh-Hans, zh-Hant), `stats_steps` (zh-Hans, zh-Hant),
    `shield_subtitle_no_emergency` (ja, zh-Hans, zh-Hant), `home_emergency_value` (ja, zh-Hans, zh-Hant)
  - iOS-only:
    - home and notifications: `home_hero_off_body`, `home_hero_on_body`, `home_state_shielded`, `notif_siren_body`,
      `notif_walk_body` (ja, zh-Hans, zh-Hant); `home_state_free_time`, `home_state_granted`, `home_state_strict`,
      `home_state_warned`, `notif_warning_body` (zh-Hans, zh-Hant)
    - motion: `motion_denied_body` (ja), `motion_denied_title` (zh-Hant), `onb_motion_body` (ja, zh-Hans, zh-Hant),
      `onb_motion_title` (ja), `onb_motion_skip_warning` (ja, zh-Hant)
    - onboarding: `onb_apps_body` (ja), `onb_apps_count` (zh-Hans, zh-Hant), `onb_done_body_ios`, `onb_intro_body_ios`,
      `onb_notif_body`, `onb_screentime_intro`, `onb_screentime_shield` (ja, zh-Hans, zh-Hant), `onb_screentime_local`
      (zh-Hans, zh-Hant)
    - settings: `settings_apps`, `settings_privacy_body` (ja, zh-Hans, zh-Hant); `settings_apps_value`,
      `settings_emergency_caption`, `settings_free_time_caption`, `settings_free_time_pending`, `settings_minutes_value`
      (zh-Hans, zh-Hant); `settings_language_caption` (ja)
    - stats and walking: `stats_chart_a11y`, `stats_days`, `stats_streak_days`, `walk_done_body`, `walk_emergency_hint`,
      `walk_progress` (zh-Hans, zh-Hant); `walk_siren_hint` (zh-Hans)
- `InfoPlist.xcstrings`: `NSMotionUsageDescription` (ja: space convention, "ShortsHunter が").

Validation (Python):
- Both catalogs parse as JSON. The writer is byte-identical on an unchanged round trip, so the formatting is unchanged.
- Key set and order unchanged: 114 + 2 keys, 583 string units, every key has en, ko, ja, zh-Hans and zh-Hant, every
  unit has state `translated`.
- en and ko are byte-equal to `HEAD`. Every unit has the same placeholder multiset as en; ja/zh stay plain units where en
  has plural variants.
- No zh number spacing, no ja Latin-word spacing gaps, none of the replaced variants left.
- `check_release_docs.py` now also counts every glossary term in the iOS catalogs (column 2): 0 variants, 0
  wrong-script characters.

### Verify (after 1b)
```
== l10n: 153 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings
== unit tests: 286/286 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 5s
disclosure: 85 strings compared (5 locales), 0 mismatches
== release docs check: 0 findings
iOS catalog validation: OK
```
Open questions from attempt 1: Q1 fixed above, Q2 resolved by the merge (§v1.7 points to the merged TODO section),
Q3 accepted by the Lead (no trademarks in App Store keywords).

## Files changed
`res/` = `app/src/main/res/`.
- `res/values-ja/`, `res/values-b+zh+Hans/`, `res/values-b+zh+Hant/` (new) — one file per default string file
  (`strings.xml`, `strings_components.xml`, `strings_home.xml`, `strings_onboarding.xml`, `strings_overlay.xml`,
  `strings_settings.xml`, `strings_stats.xml`): same names, same key order, same placeholders, `<plurals>` with `other`
  only, no `translatable="false"` keys. 153 keys per locale.
- `docs/release/privacy_policy_en.md`, `privacy_policy_ko.md` — v1: Android table (screen structure YouTube/Instagram,
  package name for TikTok family + "left" signal, steps only as a daily total, settings, emergency log 30 days, daily
  statistics 90 days + 3 streak numbers, call/screen state), free time adds no data, iOS section (Screen Time, opaque
  tokens, threshold events, pedometer, App Group storage, local notifications, own iPhone backup), retention, permissions
  per platform. Korean stays the primary text.
- `docs/release/privacy_policy_ja.md`, `privacy_policy_zh-Hans.md`, `privacy_policy_zh-Hant.md` (new) — translations.
- `docs/release/play_listing_draft.md` — now "Store listing draft (v1)": Google Play listing per locale (ko default,
  en, ja, zh-CN, zh-TW: title, short, keywords/tags, full description), App Store listing per locale (name, subtitle,
  keywords, description; iOS described as app-level per D11), App Store notes (App Privacy "Data Not Collected",
  age rating, review notes, China ICP), category, content rating, Data safety (with "why the v1 stats don't count"),
  other App content items.
- `docs/release/accessibility_declaration.md` — v1: TikTok family by package name only (justification, Play answers,
  resubmission note), §4 disclosure verbatim from the resources in all 5 locales (generated, script-checked), service
  label/description, screen order and gating, video shot list with the TikTok scene.
- `docs/release/runtime_test_plan.md` — header points to §v1; MVP row O1 no longer lists TikTok as "No"; new §v1
  (setup, M12-R1..R4, M14-1..7, M13-1..4, M16-1..8, M17-R1..R10, M18-1..5, iOS-1..14, v1 pass criteria).
- `docs/release/closed_testing.md` — host all 5 policies, add listing translations, scope/risk lines for TikTok.
- `docs/release/check_release_docs.py` (new) — re-runnable check for AC3/AC4/AC5 (overlay lengths, glossary audit,
  listing limits, disclosure verbatim). Read-only, exit 1 on findings.
- `CLAUDE_CODE_TODO.md` — one appended runtime item (M18 localization on device).
- `docs/reports/M18_report.md` — this report.

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| AC1 `l10n_check.py --strict-identical` → 0 errors, 4 locales | `== l10n: 153 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings`. Extra script check: same key order per file as `values/` in all 4 locale dirs (28 files OK), every locale plural has exactly `other` | PASS |
| AC2 lint 0 errors (MissingTranslation, ExtraTranslation, StringFormat*, MissingQuantity, Typos) | `local_verify.sh` → `lint: 0 errors, 7 warnings`; the 7 warnings are 2 `AndroidGradlePluginVersion` + 5 `GradleDependency` (unchanged from M17). New dirs were packaged (`app/build/intermediates/packaged_res/debug/packageDebugResources/values-ja`, `values-b+zh+Hans`, `values-b+zh+Hant`) | PASS |
| AC3 glossary audit, no conflicting variants | `python docs/release/check_release_docs.py` → every 05 §5 column counted (table below), 0 variant hits, 0 wrong-script characters (zh-Hans has no Traditional-only and zh-Hant no Simplified-only characters from a 68-pair list) | PASS |
| AC4 overlay limits ja/zh (title ≤ 16, body ≤ 24 with realistic numbers) | Longest per locale below; numbers = largest settings values (wait 30 s, 1000 steps, 3 emergency, 120 min) | PASS |
| AC5 release docs per §2 exist and agree with the app | 5 privacy policies, 5 Play + 5 App Store listings (all limits OK, table below), declaration v1 (85/85 disclosure strings verbatim), Data safety rationale, runtime plan §v1; 16 claims spot-checked against code (table below) | PASS |
| AC6 `local_verify.sh` green | Summary below | PASS |

## Verify
- `bash tools/verify/local_verify.sh` (Git Bash, after the last edit):
  ```
  == unit tests: 286/286 passed, 0 failures, 0 errors, 0 skipped
  == lint: 0 errors, 7 warnings
  == kotlin warnings: 0
  BUILD SUCCESSFUL in 7s
  ```
  (286 = unchanged test count: M18 adds no Kotlin code.)
- `python tools/verify/l10n_check.py --strict-identical` → `153 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant: 0 errors, 0 warnings`
- `bash tools/verify/design_audit.sh` → `== design audit: clean`
- `python docs/release/check_release_docs.py` → `== release docs check: 0 findings`
- Line endings: all new/changed files LF (`.gitattributes` `eol=lf`).

### Key counts per locale
| Dir | strings | plurals (items) | total |
|---|---|---|---|
| `values` (en) | 133 | 20 (40: one + other) | 153 |
| `values-ko` | 133 | 20 (20: other) | 153 |
| `values-ja` | 133 | 20 (20: other) | 153 |
| `values-b+zh+Hans` | 133 | 20 (20: other) | 153 |
| `values-b+zh+Hant` | 133 | 20 (20: other) | 153 |

### Glossary audit (count in Android strings | iOS catalogs | that locale's privacy policy; regenerated in FX5)
| Concept | ja | zh-Hans | zh-Hant |
|---|---|---|---|
| Shorts | ショート 8 \| 3 \| 2 | Shorts 8 \| 3 \| 2 | Shorts 8 \| 3 \| 2 |
| Reels | リール 5 \| 0 \| 2 | Reels 5 \| 0 \| 2 | Reels 5 \| 0 \| 2 |
| TikTok | TikTok 7 \| 2 \| 3 | TikTok（抖音） 7 \| 2 \| 1 | TikTok 7 \| 2 \| 3 |
| short-form video | ショート動画 8 \| 2 \| 2 | 短视频 8 \| 2 \| 2 | 短影音 8 \| 2 \| 2 |
| short-form session | ショート動画の視聴 1 \| 0 \| 1 | 短视频观看 1 \| 0 \| 1 | 短影音觀看 1 \| 0 \| 1 |
| warning | 警告 10 \| 1 \| 6 | 警告 10 \| 1 \| 5 | 警告 10 \| 1 \| 5 |
| siren | サイレン 25 \| 8 \| 12 | 警报 26 \| 8 \| 13 | 警報 26 \| 8 \| 13 |
| steps | 歩 24 \| 35 \| 19 | 步 21 \| 24 \| 13 | 步 21 \| 24 \| 13 |
| steps to unlock | 解除に必要な歩数 2 \| 2 \| 1 | 解锁所需步数 2 \| 2 \| 1 | 解鎖所需步數 2 \| 2 \| 1 |
| emergency unlock | 緊急解除 10 \| 11 \| 8 | 紧急解锁 10 \| 11 \| 8 | 緊急解鎖 10 \| 11 \| 8 |
| Sleep mode | おやすみモード 2 \| 2 \| 1 | 睡眠模式 2 \| 2 \| 1 | 睡眠模式 2 \| 2 \| 1 |
| bedtime | 就寝時間 3 \| 4 \| 2 | 就寝时间 3 \| 4 \| 2 | 就寢時間 3 \| 4 \| 2 |
| free time | フリータイム 9 \| 10 \| 8 | 自由时间 9 \| 10 \| 8 | 自由時間 9 \| 10 \| 8 |
| resisted | 我慢できた 2 \| 1 \| 2 | 忍住了 2 \| 1 \| 2 | 忍住了 2 \| 1 \| 2 |
| streak | 連続記録 6 \| 4 \| 7 | 连续天数 / 连续N天 6 \| 4 \| 7 | 連續天數 / 連續N天 6 \| 4 \| 7 |
| watch time | 視聴時間 4 \| 0 \| 4 | 观看时长 4 \| 0 \| 4 | 觀看時間 4 \| 0 \| 4 |
| Stats | 統計 5 \| 2 \| 9 | 统计 5 \| 2 \| 9 | 統計 5 \| 2 \| 9 |
| Settings | 設定 17 \| 7 \| 8 | 设置 18 \| 7 \| 8 | 設定 20 \| 9 \| 8 |
| setup | セットアップ 1 \| 2 \| 0 | 设置向导 1 \| 2 \| 0 | 設定精靈 1 \| 2 \| 0 |
| accessibility service | ユーザー補助サービス 4 \| 0 \| 3 | 无障碍服务 4 \| 0 \| 3 | 無障礙服務 4 \| 0 \| 3 |
| Physical activity permission | 身体活動の権限 4 \| 0 \| 1 | 身体活动权限 4 \| 0 \| 1 | 體能活動權限 4 \| 0 \| 1 |
| battery optimization | 電池の最適化 5 \| 0 \| 0 | 电池优化 5 \| 0 \| 0 | 電池最佳化 5 \| 0 \| 0 |
| Screen Time (iOS) | スクリーンタイム 0 \| 9 \| 4 | 屏幕使用时间 0 \| 9 \| 4 | 螢幕使用時間 0 \| 9 \| 4 |

Variants checked (0 hits in strings): e.g. ja ショーツ / リールズ / 短尺動画 / セッション / ストリーク / 連続日数 / 自由時間 /
バッテリーの最適化 / アクセシビリティ / 初期設定; zh-Hans 短影片 / 会话 / 警笛 / 解锁步数 / 连续记录 / 观看时间 / 设定 / 辅助功能 /
体能活动 / 电池最佳化 / bare "TikTok" without （抖音）; zh-Hant 短視頻 / 連續紀錄 / 觀看時長 / 設置 / 協助工具 / 身體活動 /
電池優化 / 就寝 (Simplified 寝). Two self-found variants were fixed before the final run: ja `home_streak_label` used
連続日数 → (after review minor 9) "サイレンも緊急解除もなかった日の連続記録"; zh-Hans "走完设定的步数" (设定 next to the Settings term 设置) → "走完指定的步数".
Doc-only notes: zh-Hans policy lists "TikTok、TikTok Lite" and zh-Hant policy "抖音" as product names of the TikTok family
(not the UI term). ja 警報 appears once, in `overlay_siren_title` ("🚨 ショート視聴警報 🚨" = "Shorts alert"), mirroring ko
경보; it is not a ja glossary term (siren = サイレン is used everywhere else).

### Overlay strings (largest realistic numbers substituted)
| Locale | Longest title (≤ 16) | Longest body (≤ 24) |
|---|---|---|
| ja | 14 `overlay_warning_title` "ショート視聴、見つけました！" | 22 `overlay_steps_unavailable_body` "歩数計測には身体活動の権限を許可してください" |
| zh-Hans | 15 `overlay_warning_title` "抓到你在看 Shorts 了！" | 17 `overlay_sleep_body` "Shorts 看够了，快去睡觉吧。" (siren steps "走路即可停止 · 还剩1000步" = 16) |
| zh-Hant | 15 `overlay_warning_title` "抓到你在看 Shorts 了！" | 17 `overlay_sleep_body` "Shorts 看夠了，快去睡覺吧。" (siren steps 16) |
| ko (reference) | 14 `overlay_steps_unavailable_title` | 23 `overlay_steps_unavailable_body` |

Other ja bodies: siren steps "歩くと止まります · あと1000歩" 18, free time "今日の残りフリータイム：120分" 16, warning "30秒以内に離れてください" 13,
emergency "緊急解除（残り3回）" 10.

### Store listing limits (Python: code points; App Store keywords in UTF-8 bytes; regenerated in FX5)
| Locale | Play title / short / full | App Store name / subtitle / keywords (bytes) / description |
|---|---|---|
| ko | 21/30 · 54/80 · 1314/4000 | 21/30 · 14/30 · 92/100 · 1033 |
| en | 27/30 · 80/80 · 2456/4000 | 27/30 · 29/30 · 85/100 · 1902 |
| ja | 25/30 · 53/80 · 1378/4000 | 25/30 · 14/30 · 100/100 · 1052 |
| zh-Hans | 20/30 · 52/80 · 1123/4000 | 20/30 · 12/30 · 86/100 · 826 |
| zh-Hant | 20/30 · 52/80 · 1119/4000 | 20/30 · 12/30 · 86/100 · 854 |

### Release-doc claims spot-checked against code (AC5)
| # | Claim (doc) | Code evidence | OK |
|---|---|---|---|
| 1 | No internet permission (policy §1, Data safety) | `AndroidManifest.xml`: only `VIBRATE`, `ACTIVITY_RECOGNITION` | yes |
| 2 | TikTok family recognized from the package name alone, screen content not read (policy §2, declaration §2-3) | `detect/ShortFormClassifier.kt:27` `if (rule.wholeApp) return true` before any node is visited; `ShortFormRules.WHOLE_APP`; no dump for whole-app packages (`ShortsHunterService.kt:232`) | yes |
| 3 | TikTok family = TikTok, TikTok Lite, Douyin… (5 packages) | `detect/TargetApps.kt` `TIKTOK` (musically, trill, musically.go, aweme, aweme.lite) | yes |
| 4 | Stats = per local date: sessions, resisted, sirens, steps walked, emergency unlocks, watch time; no package names | `stats/DailyStats.kt` (fields + KDoc "no package names, no screen content") | yes |
| 5 | Stats kept 90 days, deleted automatically | `StatsMath.KEEP_DAYS = 90`; `apply` keeps `oldest..today + MAX_FUTURE_DAYS` | yes |
| 6 | Three streak numbers (first day, last unclean day, best streak) | `StatsRepository` keys `first_day`, `last_unclean_day`, `best_streak` (lines 215-218) | yes |
| 7 | Emergency log 30 days | `settings/EmergencyLog.kt` `prune(..., keepDays = 30)` | yes |
| 8 | Excluded from cloud backup and device transfer | Manifest `allowBackup="false"`, `fullBackupContent="false"`; `xml/data_extraction_rules.xml` excludes every domain | yes |
| 9 | Store builds cannot record screen content; dump toggle only in developer builds | `ShortsHunterService.kt:232` `BuildConfig.DEBUG && s.debugDump`; `SettingsScreen.kt:221` developer section `if (BuildConfig.DEBUG)`; onboarding debug line `if (BuildConfig.DEBUG)` | yes |
| 10 | Free time 0-120 min, vibration 0-10, steps 10-1000, wait 0-30 s | `settings/AppSettings.kt` ranges (lines 61-67) | yes |
| 11 | 3 emergency unlocks/day, then 30 min strict | `AlertConfig.emergencyDailyLimit = 3`, `strictWindowMs = 30 min` | yes |
| 12 | Preview 3 s | `effects/AlertPreview.kt` `PREVIEW_MS = 3_000L` | yes |
| 13 | Sleep mode default 23:00-07:00 | `AppSettings` `sleepStartMinute = 23 * 60`, `sleepEndMinute = 7 * 60` | yes |
| 14 | Language row only on Android 13+ | `SettingsScreen.kt:190` `SDK_INT >= TIRAMISU` | yes |
| 15 | Keyboard package read only to ignore keyboards, not stored (policy §2) | `ShortsHunterService.currentImePackage()` (read per event, passed to `GoneFilter`) | yes |
| 16 | iOS: "Data Not Collected", iOS 17.4+, grant 10 min default, warning 1 min before only for free time ≥ 2 min | `wave5/M15`: `ios/Resources/PrivacyInfo.xcprivacy` (no collected types, no tracking), `project.yml` 17.4, `HunterSettings.unlockGrantMin = 10`, `ThresholdPlan.warningTime` (> 1 min) | yes |

## Translation decisions
- Voice (05 §4): ja です/ます, friendly, playful in overlays ("ショート視聴、見つけました！"); zh 你, short sentences
  ("抓到你在看 Shorts 了！").
- Android system terms as the platform shows them: ja ユーザー補助 / 身体活動 / 電池の最適化 / 「最適化しない」（「制限なし」）;
  zh-Hans 无障碍 / 身体活动 / 电池优化 / “不优化”（“无限制”）; zh-Hant 無障礙 / 體能活動 / 電池最佳化 / 「不要最佳化」（「無限制」）.
  Tap = タップ / 点按 / 輕觸; app = アプリ / 应用 / 應用程式; screen = 画面 / 屏幕 / 畫面 (display "螢幕" for screen off).
- Typography: half-width space between Latin words and CJK (Google style: "TikTok を", "ShortsHunter 检测"), none between
  digits and counters in UI strings ("あと1000歩", "还剩1000步") to keep overlays short; quotes 「」 (ja, zh-Hant) and “” (zh-Hans).
- The service label (`a11y_service_label`) and the developer option name are quoted identically in the consent hint
  and the debug-dump line of each locale.
- `settings_language_current` = 日本語 / 简体中文 / 繁體中文 (each language's own name).
- zh-Hans uses "TikTok（抖音）" everywhere the app names TikTok (glossary); the service description avoids nested
  parentheses ("例如 TikTok（抖音）").
- "default" in ja = デフォルト (as in `settings_language_system`), not 初期設定, which would collide with setup.
- Disclosure (`onb_a11y_*`, `a11y_service_description`): every statement translated one-to-one (what is read incl. the
  TikTok sentence, why, not stored/sent + no internet permission, no actions, other-app signal "left the short-form
  video", consent hint incl. non-consent consequence and "come back at any time", debug-dump opt-in, default off).

## Design system checklist (04 §8, items that apply)
- No code or layout change. Overlay copy respects the CJK limits (§8 overlay text); `design_audit.sh` clean.

## Localization checklist (05 §2-§3)
- Keys added: ja / zh-Hans / zh-Hant for all 153 translatable keys (en + ko unchanged).
- Positional placeholders identical per key; plurals `other` only; durations via `duration_hm` / `duration_m`
  (ja "%1$d時間%2$d分", zh "%1$d小时%2$d分钟" / "%1$d小時%2$d分鐘"); no sentence concatenation added.
- `locales_config.xml` already lists en, ko, ja, zh-Hans, zh-Hant (unchanged, Lead-owned).

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- How the translations render on a device (clipping at large font sizes, per-app language switch, zh-TW/zh-HK vs
  zh-CN/zh-SG resolution, ICU list formatting, localized dates/weekdays): runtime plan §v1.6 M18-1..M18-5 and the new
  TODO item.
- iOS rows (§v1.7) need a Mac build and an iPhone.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- Added directly (M18 owns the file): §v1.6 M18-1 (all screens per locale, language row names), M18-2 (overlay cards
  with max numbers), M18-3 (locale resolution zh-TW/HK/CN/SG, ja, fallback en), M18-4 (list formatting, weekday labels,
  dates, durations), M18-5 (disclosure + Accessibility-settings label per locale). §v1 also carries every row of the
  M12-M17 reports (IDs kept) and the 14 iOS rows of the M15 report.

## Open questions / assumptions
1. **(Fixed in 1b)** **en/ko `onb_activity_body` vs v1 stats:** it says "Your steps are never stored or sent
   anywhere" / "걸음 기록은 저장하거나 전송하지 않아요", but since D10 the app stores a daily "steps walked" count on the
   device. I translated it faithfully (ja/zh say the same). Suggested en: "Your steps never leave your phone. Only a
   daily step count is kept for your stats." The privacy policies describe the real behavior (steps only as a daily
   total, on device).
2. **(Done in 1b)** **iOS String Catalog alignment:** the catalog is not in this worktree. Wording to mirror there: ja
   ショート / リール / フリータイム / 我慢できた / 連続記録 / ショート動画の視聴回数; zh-Hans "TikTok（抖音）", 警报 for siren;
   overlay/shield titles as in `strings_overlay.xml`.
3. **(Resolved by the merge)** `CLAUDE_CODE_TODO.md` "iOS (Mac required)" existed only on `wave5/M15` at attempt 1. Runtime plan §v1.7 points to
   it by name and copies the 14 iOS rows from the M15 report, so it stays valid after the merge.
4. **(Accepted by the Lead)** App Store keywords contain no third-party trademarks (Apple 2.3.7), so "tiktok", "youtube", "instagram", "reels"
   are left out; Play has no keyword field. Human decision if broader keywords are wanted.
5. `docs/release/check_release_docs.py` sits in my owned folder; the Lead may move it to `tools/verify/` for FINAL_V1.
6. App Store/Play copy uses "ShortsHunter - Shorts Siren" (en) / "ShortsHunter - 쇼츠 경보기" (ko, kept from M10) as titles;
   trademark wording still marked `<REVIEW>` for the human.
7. Store copy in zh uses Google-style spaces around numbers ("100 步"); UI strings do not (overlay limits). Purely
   stylistic.

## blocked_by
- none

## contract_change_request
- none
