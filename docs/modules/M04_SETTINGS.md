# M04 — Settings & emergency log persistence

## Owned files
- `settings/AppSettings.kt` (pure), `settings/EmergencyLog.kt` (pure)
- `settings/SettingsRepository.kt`, `settings/EmergencyLogRepository.kt` (androidx/kotlinx tier)
- tests `settings/AppSettingsTest.kt`, `settings/EmergencyLogTest.kt`

## Inputs (read-only)
`alert/AlertContracts.kt` (`AlertConfig`, `EmergencyLogPort`).

## AppSettings (exact fields — M07/M08/M09 depend on these names)
```kotlin
data class AppSettings(
    val vibrationCount: Int = 3,          // 1..10
    val warningDelaySec: Int = 3,         // 0..30
    val sirenVolume: Float = 1.0f,        // 0.1..1.0
    val unlockSteps: Int = 100,           // 10..1000
    val stopSirenOnExit: Boolean = false, // D1
    val sleepEnabled: Boolean = true,
    val sleepStartMinute: Int = 23 * 60,  // 0..1439, D2
    val sleepEndMinute: Int = 7 * 60,     // 0..1439
    val youtubeEnabled: Boolean = true,
    val instagramEnabled: Boolean = true,
    val onboardingDone: Boolean = false,
    val debugDump: Boolean = false,
) {
    fun normalized(): AppSettings          // coerce every numeric field into its range
    fun toAlertConfig(): AlertConfig       // uses normalized values; warningDelayMs = sec*1000; other AlertConfig fields default
    fun enabledPackages(): Set<String>     // youtube/instagram package names by toggle
    companion object {
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_INSTAGRAM = "com.instagram.android"
        val VIBRATION_RANGE: IntRange; val DELAY_RANGE: IntRange; val STEPS_RANGE: IntRange
        val VOLUME_RANGE: ClosedFloatingPointRange<Float>; val MINUTE_RANGE: IntRange
    }
}
```

## EmergencyLog (pure)
```kotlin
object EmergencyLog {
    fun countOnDay(entries: List<Long>, nowMs: Long, zone: java.time.ZoneId): Int   // entries on the same local date as nowMs
    fun prune(entries: List<Long>, nowMs: Long, keepDays: Int = 30): List<Long>    // drop entries older than keepDays*24h, sorted asc
    fun encode(entries: List<Long>): String    // comma-separated
    fun decode(raw: String?): List<Long>       // tolerant: blank/null → empty, skips bad tokens
}
```

## SettingsRepository
```kotlin
class SettingsRepository private constructor(context: Context) {
    val settings: Flow<AppSettings>                          // normalized; defaults when unset; IOException → emit defaults
    suspend fun update(transform: (AppSettings) -> AppSettings)  // stores transform(current).normalized()
    companion object { fun get(context: Context): SettingsRepository }  // process singleton, uses applicationContext
}
```
DataStore Preferences, file name `settings`, delegate declared top-level (`private val Context.settingsStore by preferencesDataStore("settings")`).

## EmergencyLogRepository : EmergencyLogPort
```kotlin
class EmergencyLogRepository private constructor(context: Context) : EmergencyLogPort {
    val entries: StateFlow<List<Long>>        // for UI
    override fun usedToday(nowMs: Long): Int  // synchronous, from in-memory StateFlow value, ZoneId.systemDefault()
    override fun record(atMs: Long)           // updates memory immediately (main thread), persists async (pruned)
    companion object { fun get(context: Context): EmergencyLogRepository }
}
```
Separate DataStore file `emergency_log`, single string key. Internal scope `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`; load on init.

## Acceptance criteria
- AC1 Defaults equal the spec values; `normalized()` clamps out-of-range values for every numeric field (tests).
- AC2 `toAlertConfig()` maps fields (delay ms, volume, steps, vibration, stopSirenOnExit) (test).
- AC3 `enabledPackages()` for all 4 toggle combinations (test).
- AC4 `countOnDay` respects local-midnight boundaries in a non-UTC zone (Asia/Seoul) (test).
- AC5 `prune` drops >30-day entries; `encode/decode` round-trip; `decode` tolerates garbage (tests).
- AC6 Repositories: singletons, normalized writes, read failure → defaults, `record` visible to `usedToday` synchronously (code review; androidx tier unverified → CLAUDE_CODE_TODO).
- AC7 Every AppSettings field persisted with its own key; missing key → default.
