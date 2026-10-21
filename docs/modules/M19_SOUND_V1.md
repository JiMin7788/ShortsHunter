# M19 — Alarm sound v1 ("Shorts Patrol", D15) — temporary set, replaceable

Binding: `docs/06_SOUND.md` (asset contract + behaviour), `docs/00_PROJECT_OVERVIEW.md` D6, D15, P4.
Lead already did: assets (`res/raw{,-ko,-en}/siren*.wav`, `ios/Resources/{siren,siren_loop,unlock_fanfare}.wav`),
generator `tools/sound/generate_sounds.py`, contract (`AlertEffect.UpdateSiren`, `AlertEffect.PlayUnlockSound`,
`SirenPort.progress`, `SirenPort.playUnlock` — default no-ops) and the controller mapping.

## FS1 — Android (owns for this module: `alert/AlertStateMachine.kt` + test, `alert/AlertController.kt` test,
`effects/SirenPlayer.kt`, `effects/AlertPreview.kt` (+ tests), `effects/AlarmVolumeGuard.kt` if needed)
- State machine: in Siren + Step with steps left → also emit `UpdateSiren(rem, total = max(cfg.unlockSteps, rem))`;
  when the last step is walked → after the siren stop effects emit `PlayUnlockSound(cfg.sirenVolume)` (then the D3
  re-detect effects as today). Never on emergency, ScreenOff, CallStarted, in-call, StepsUnavailable, D1 exit. Tests.
- SirenPlayer: start = `siren_intro` once then `siren` looped gaplessly (`setNextMediaPlayer` or completion listener);
  `progress()` sets `PlaybackParams` speed = pitch = 1.0 − 0.38 × walked/total on the loop player (also remembered if
  progress arrives during the intro); `playUnlock()` plays `siren_unlock` once on USAGE_ALARM under `AlarmVolumeGuard`
  (acquire/release exactly once, released on completion, on `stop()`, on `start()`, on error); `stop()` stops
  everything and restores volume as today. Pure helpers (speed curve) unit-tested; MediaPlayer paths by review.
- AlertPreview: loop only (no intro), speed 1.0.
- Runtime rows (TODO + report): intro then loop, slows while walking, fanfare + voice on unlock in ko/en, no voice in
  ja/zh, emergency/screen off/call never play the fanfare, volume restored after the fanfare.

## FS2 — iOS (owns `ios/**`)
Notification sound stays `siren.wav` (regenerated); walking screen loops `siren_loop.wav` with `enableRate`, rate =
1.0 − 0.38 × walked/total; `unlock_fanfare.wav` once when the walk completes (not on emergency); project.yml resources;
P4 interruption handling unchanged; core helper for the rate curve + tests if it lives in the core.
