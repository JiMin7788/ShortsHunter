# 06 — Sound (alarm audio) — asset contract

**Status: TEMPORARY set (sound v1, 2026-10-22).** The human will replace the sounds; everything below is built so that a
replacement is a file swap (same names) or a change to `tools/sound/generate_sounds.py`, with no code change.

## Concept ("Shorts Patrol", D15)
Comic-urgent, meme-able: a megaphone voice line → a kazoo-coloured police "wee-woo" loop with a cartoon "boing" → the
loop slows down and drops in pitch as you walk ("deflating") → a victory fanfare + a voice line when the steps are done.
All tones are synthesized in `tools/sound/generate_sounds.py` (no samples, no copyrighted audio). It must never imitate
an official civil-defence / emergency alert pattern. Voice lines are Windows TTS placeholders
(`tools/sound/voice/*.wav`) — replace with recordings or a voice whose licence allows commercial use before release.

## Android assets (`app/src/main/res/`)
| File | When | Spec |
|---|---|---|
| `raw/siren_intro.wav` | once, before the loop | ≤ 6 s; default = language-neutral "whoop" (no voice) |
| `raw/siren.wav` | looped while the siren runs (also the 3 s settings preview) | seamless loop, 1-3 s |
| `raw/siren_unlock.wav` | once, after the last step | ≤ 5 s; default = fanfare only |
| `raw-ko/…`, `raw-en/…` | `siren_intro.wav`, `siren_unlock.wav` with a voice line | same specs; other locales fall back to `raw/` |

Format for all: WAV PCM 16-bit mono 44.1 kHz (MediaPlayer-safe), peak ≈ −0.5 dBFS, energy mostly 700-3000 Hz (phone
speakers). Add a locale by adding `raw-<lang>/siren_intro.wav` + `siren_unlock.wav`.

## Behaviour (code, not assets)
- Siren start: intro once → loop (gapless). Settings preview plays the loop only.
- Each step: playback speed + pitch fall linearly from 1.0 to 0.62 as `walked / total` goes 0 → 1 (`PlaybackParams`).
- Unlock (steps done only — not emergency, screen off, call or D1 exit): siren stops, `siren_unlock` plays once on the
  alarm stream under the same `AlarmVolumeGuard` baseline; a new siren or a stop cuts it. P4 is unchanged.

## iOS assets (`ios/Resources/`)
| File | Use |
|---|---|
| `siren.wav` | notification sound (≤ 30 s): whoop + loop ×3 |
| `siren_loop.wav` | walking-screen loop; `AVAudioPlayer.rate` follows walking progress (1.0 → 0.62) |
| `unlock_fanfare.wav` | played once when the walk completes |
iOS uses no voice lines yet (one bundle for all locales); localized voice needs `*.lproj` variants later.
