# M09 — Onboarding, home, navigation (Compose)

## Owned files
- `MainActivity.kt` (rewrite), `ui/onboarding/OnboardingScreen.kt`, `ui/home/HomeScreen.kt`, `ui/Permissions.kt`
- `res/values/strings_onboarding.xml`

## Inputs (read-only)
M04 repositories/AppSettings, M08 `SettingsScreen(onBack)` (signature only — may not exist yet while you work; code against it).

## Permissions.kt (android tier helpers)
```kotlin
object Permissions {
    const val SERVICE_CLASS = "com.shortshunter.app.detect.ShortsHunterService"
    fun isAccessibilityEnabled(context: Context): Boolean      // parse ENABLED_ACCESSIBILITY_SERVICES, case-insensitive ComponentName match
    fun hasActivityRecognition(context: Context): Boolean      // true below API 29
    fun isIgnoringBatteryOptimizations(context: Context): Boolean
    fun accessibilitySettingsIntent(): Intent
    fun batteryOptimizationSettingsIntent(): Intent            // ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS (no permission needed)
}
```

## MainActivity
`ComponentActivity`, `setContent { MaterialTheme { … } }`. A `resumeTick` mutableState incremented in `onResume`
and passed to screens so permission status refreshes. Navigation = local state: `onboardingDone == false` → Onboarding;
else Home ⇄ Settings.

## OnboardingScreen(resumeTick: Int, onDone: () -> Unit)
Pager-less step list (one step visible, 다음/이전 buttons):
1. 소개 — what the app does (siren + steps), honestly states it is loud.
2. **접근성 권한 안내 (prominent disclosure, Play policy)** — what is read (화면 구조, YouTube·Instagram만), why
   (Shorts/릴스 감지), not stored, not transmitted, no actions performed on other apps. Button "동의하고 설정 열기" opens
   accessibility settings; status line shows 켜짐/꺼짐. "다음" enabled only when enabled.
3. 신체 활동 권한 — explains step counting; requests `ACTIVITY_RECOGNITION` via `rememberLauncherForActivityResult(RequestPermission)` on API 29+; skippable with warning that 긴급 해제 판정처럼 사이렌이 바로 꺼짐 (E6).
4. 배터리 최적화 — explain Samsung kills background services; button opens battery optimization settings; skippable.
5. 완료 — writes `onboardingDone = true` then `onDone()`.

## HomeScreen(resumeTick: Int, onOpenSettings: () -> Unit, onRerunOnboarding: () -> Unit)
Status cards: 접근성 서비스 on/off (tap → settings), 걸음 권한, 배터리 최적화 예외, 오늘 긴급 해제 n/3, current D1 mode.
Buttons: 설정, 온보딩 다시 보기 (sets onboardingDone=false).

## Acceptance criteria
- AC1 Prominent disclosure content as listed; consent button precedes opening settings (Play requirement).
- AC2 Runtime permission request only on API 29+; denial handled.
- AC3 Status refreshes on resume (resumeTick).
- AC4 Permissions.kt is android tier (compiles in sandbox); ComponentName matching handles both short and full forms.
- AC5 All strings in `strings_onboarding.xml`.
- AC6 Compose files logged as unverified (androidx tier).
