# M08 — Settings screen (Compose)

## Owned files
- `ui/settings/SettingsScreen.kt`, `res/values/strings_settings.xml`

## Inputs (read-only)
M04 `AppSettings`, `SettingsRepository`, `EmergencyLogRepository`.

## API
```kotlin
@Composable fun SettingsScreen(onBack: () -> Unit)
```
Obtains repositories via `get(LocalContext.current)`; `collectAsState(initial = AppSettings())`; writes via
`rememberCoroutineScope().launch { repo.update { it.copy(...) } }`. Material3 only, no new dependencies.
`@OptIn(ExperimentalMaterial3Api::class)` allowed for TopAppBar.

## Content (Korean strings in strings_settings.xml)
1. 감지 대상: switches YouTube Shorts / Instagram 릴스.
2. 경고: vibration count (1-10 stepper or slider), wait seconds (0-30).
3. 사이렌: volume slider (10-100%), switch "Shorts를 나가면 사이렌 끄기" (stopSirenOnExit) with caption "끄면 걸음을 채워야만 멈춰요".
4. 해제: unlock steps (10-1000, step 10).
5. 취침 모드: enable switch, start/end time rows opening `android.app.TimePickerDialog` (24h); caption explaining vibration+overlay only.
6. 긴급 해제 기록: today's count "오늘 n / 3회", list of last 30 days entries (newest first, `yyyy-MM-dd HH:mm`), empty state text.
7. 개발자 (only when `BuildConfig.DEBUG`, D7): debug dump switch with warning caption (screen structure saved to app files, dev only).
Back via TopAppBar navigation icon + system back (`BackHandler`).

## Acceptance criteria
- AC1 Every AppSettings field except `onboardingDone` editable, ranges match M04 constants (use `AppSettings.*_RANGE`).
- AC2 Writes go through `update { copy }` only; no direct DataStore access.
- AC3 Emergency log section reads `EmergencyLogRepository.entries`.
- AC4 All strings in `strings_settings.xml`; no hard-coded user-facing text.
- AC5 Compiles against Compose BOM 2024.12.01 APIs (androidx tier → unverified, logged).
