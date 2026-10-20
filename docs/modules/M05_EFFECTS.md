# M05 — Alert effects: vibration, siren, overlay (android tier)

## Owned files
- `effects/VibrationController.kt` : `VibrationPort`
- `effects/SirenPlayer.kt` : `SirenPort`
- `effects/OverlayPresenter.kt` : `OverlayPort`
- `res/values/strings_overlay.xml`

No `androidx.*` / `kotlinx.*` imports (must stay android tier so it compiles in the sandbox).
All methods called on main thread; all idempotent (stop/cancel/hide when not active = no-op).

## VibrationController(context: Context)
- `pulse(count)`: `count` pulses of 250 ms on / 150 ms off via `VibrationEffect.createWaveform`. API 31+ `VibratorManager.defaultVibrator`, else `Vibrator` system service. No vibrator → no-op. API 33+: pass `VibrationAttributes.createForUsage(USAGE_ALARM)`.
- `cancel()`.

## SirenPlayer(context: Context)
- `start(volume)`: already playing → only re-apply volume. Else: remember current `STREAM_ALARM` volume, set it to `max(1, round(maxAlarm * volume))` (D6, wrapped in try/catch `SecurityException`), create `MediaPlayer`, `setAudioAttributes(USAGE_ALARM, CONTENT_TYPE_SONIFICATION)`, data source from `R.raw.siren` (openRawResourceFd, close the AFD), `isLooping = true`, `prepare()`, `start()`. Any exception → release + restore volume, log.
- `stop()`: stop + release player, restore remembered alarm volume (once).

## OverlayPresenter(service: AccessibilityService)
- One root view, added via `service.getSystemService(WindowManager)` with `TYPE_ACCESSIBILITY_OVERLAY`,
  flags `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_LAYOUT_IN_SCREEN`, width MATCH_PARENT, height WRAP_CONTENT,
  gravity TOP, translucent format. Touches outside the card pass through (P4).
- `show(model, onEmergencyTap)`: attach if needed, then render model in place (no remove/add flicker).
  - `Warning(seconds)`: title `overlay_warning_title` ("쇼츠 시청 감지!!"), body counts down each second from `seconds` to 0 (`overlay_warning_body` = "%1$d초 안에 나가세요"). Amber card.
  - `Siren(steps, left)`: title `overlay_siren_title` ("🚨 쇼츠 시청 경보 🚨"), body `overlay_siren_steps` ("%1$d걸음 걸으면 꺼져요"), button `overlay_emergency` ("긴급 해제 (%1$d회 남음)") calling `onEmergencyTap`; when `left == 0` the button is disabled with `overlay_emergency_none` ("오늘 긴급 해제 모두 사용"). Background flashes red/dark-red every 500 ms.
  - `StepsUnavailableHint` (E6): title `overlay_steps_unavailable_title` ("걸음 센서를 쓸 수 없어요"), body `overlay_steps_unavailable_body` ("신체 활동 권한을 허용해야 사이렌을 걸어서 끌 수 있어요"). Gray card, no flashing, no button; auto-hides itself after 3 s.
  - `Sleep`: title `overlay_sleep_title` ("취침 시간이에요"), body `overlay_sleep_body` ("쇼츠 그만 보고 자요"). Dark blue card.
- `hide()`: remove view if attached, remove all Handler callbacks (countdown, flashing).
- Views built programmatically (D5). Text sizes in sp, padding in dp.

## Acceptance criteria
- AC1 All three classes implement their port exactly; android tier compiles (`verify.sh android`).
- AC2 API guards correct for minSdk 26 (VibratorManager 31, VibrationAttributes 33).
- AC3 SirenPlayer restores alarm volume on stop and on start failure; double start/stop safe.
- AC4 Overlay: update-in-place, countdown & flash callbacks removed on hide/model change, no leaked view.
- AC5 Only the card consumes touches (flags as specified).
- AC6 All user-visible strings in `strings_overlay.xml` (Korean).
- AC7 Runtime behavior (sound in silent mode, overlay over YouTube, vibration) logged in CLAUDE_CODE_TODO runtime section.
