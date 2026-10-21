# FS2 Agent Report — sound v1, iOS (attempt 1)

Branch: `sound/FS2` · Spec: `docs/modules/M19_SOUND_V1.md` §FS2, `docs/06_SOUND.md` (iOS assets), D15 · Owns `ios/**`.

## Spec → change

| Requirement | Change | Evidence |
|---|---|---|
| Walking screen loops `siren_loop.wav` with `enableRate`, rate = 1.0 − 0.38 × walked/total | `SirenAudio.play()` loads `siren_loop.wav` and sets `enableRate = true` before `prepareToPlay`/`play`, with `numberOfLoops = -1`; it starts at the last rate. `setProgress(walked:total:)` sets `player.rate`. `AppModel.updateSirenRate()` runs at walk start (so a resumed walk keeps its rate) and after each counted step. It uses the walking screen's own total (`LockSnapshot.walkTotal`), so the sound and "n of N" stay consistent | core `SirenRate.rate(walked:total:)` (clamped; `total <= 0` → 1.0) + `SirenRateTests` (3 tests) |
| `unlock_fanfare.wav` once when the walk completes, never on emergency / interruption | `SirenAudio.playUnlock()` (stops the loop, plays once, releases the session in `audioPlayerDidFinishPlaying`) is called only from `AppModel.counted()` when the steps reach 0. Emergency unlock (extension), day roll (`.stopSiren`), interruption, leaving the screen and backgrounding all go through `stop()`, which also cuts a running fanfare, as does a new siren | code path; device rows |
| Notification sound stays `siren.wav` (regenerated, whoop + loop ×3, 7.06 s ≤ 30 s) in the extension bundle + App Group copy | Unchanged wiring. Fix: `SirenSound.installForNotifications()` used to copy only when no file existed, so an update would keep the old sound in `Library/Sounds`. It now replaces the copy when the contents differ (`FileManager.contentsEqual`). A sound swap only changes the file, per 06 | device row |
| `project.yml` resources | App target adds `siren_loop.wav` and `unlock_fanfare.wav`. ActivityMonitor keeps `siren.wav` (notification). ShieldAction and ShieldConfiguration play no sound | PyYAML parse: all source paths exist; per-target wav list printed |
| P4 / interruption | Same observer: any `AVAudioSession` interruption stops the loop and the fanfare. `.playback` category unchanged; CallKit still not used (Q5) | `SirenAudio` doc comment; device row |

Assets checked: all three WAVs are PCM 16-bit mono 44.1 kHz. `siren_loop.wav` is 2.0 s, `unlock_fanfare.wav` 1.41 s.

## Files changed
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/SirenRate.swift` (new), `Tests/ShortsHunterCoreTests/SirenRateTests.swift` (new)
- `ios/ShortsHunter/SirenAudio.swift`, `ios/ShortsHunter/AppModel.swift`, `ios/project.yml`, `ios/README.md`
- `CLAUDE_CODE_TODO.md` (iOS header count, 4 rows), this report

## Verify
- Core (WSL Swift 6.4.1, clean copy in /tmp): `Executed 94 tests, with 0 failures (0 unexpected)` (91 before), 0 warnings.
- `project.yml` parses (PyYAML). Every listed source exists. App: siren.wav, siren_loop.wav, unlock_fanfare.wav; ActivityMonitor: siren.wav.
- LF endings on every changed file. App Swift is UNVERIFIED (no Xcode). `AVAudioPlayer.enableRate` / `rate`
  (0.5-2.0; we use 0.62-1.0) and `AVAudioPlayerDelegate` are standard iOS 17 APIs.

## Open questions / assumptions
- Leaving the walking screen during the 1.4 s fanfare cuts it ("a stop cuts it", 06). Kept simple rather than
  letting it outlive the screen.
- No localized voice lines on iOS yet (06: one bundle for all locales).

## contract_change_request
- none
