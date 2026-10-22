# 06 — Sound (alarm audio) — asset contract

**Status: TEMPORARY set (sound v1, 2026-10-22; ko medley FIX7, 2026-10-23).** The human will replace the sounds;
everything below is built so that a replacement is a file swap (same names) or a change to
`tools/sound/generate_sounds.py`, with no code change.

## Concept (D15)
- **Default / en / ja / zh — "Shorts Patrol":** comic-urgent: a megaphone voice line (en) or "whoop" → a kazoo-coloured
  police "wee-woo" loop with a cartoon "boing" → the loop slows down and drops in pitch as you walk ("deflating") → a
  victory fanfare (+ en voice line) when the steps are done. Tones are synthesized in `tools/sound/generate_sounds.py`
  (no samples, no copyrighted audio). en voice lines are Windows TTS placeholders (`tools/sound/voice/en_*.wav`).
- **ko — meme medley (FIX7):** the whole alarm is a random-feeling medley of Korean meme reactions ("엄." / "아 예?" /
  "아니요아니요아니요아니요" / "요이" / "GR" / "티원~"), no siren tone, no intro, no unlock sound: the reward is the
  embarrassment stopping. Source = the human's own recordings, voice-converted (ElevenLabs speech-to-speech, voice
  "Charlie"), in `tools/sound/voice/ko_medley/<word>_<n>.wav`. Foreign-language medleys: later, made separately.
- Never imitate an official civil-defence / emergency alert pattern.
- **Voice processing is dry only:** trim, timing, pitch/formant, EQ, compression. No reverb, echo or other space effect
  (human's rule). The ko medley gets no megaphone / pitch-up either.
- **Licence:** every voice in a release build must allow commercial use (the ElevenLabs conversion must be made on a
  paid plan; the en TTS placeholders must be replaced) — tracked in `CLAUDE_CODE_TODO.md`.

## Android assets (`app/src/main/res/`)
| File | When | Spec |
|---|---|---|
| `raw/siren_intro.wav` | once, before the loop (if `siren_intro_enabled`) | ≤ 6 s; default = language-neutral "whoop" |
| `raw/siren.wav` | looped while the siren runs (also the 3 s settings preview) | seamless loop, 1-3 s |
| `raw/siren_unlock.wav` | once, after the last step (if `siren_unlock_enabled`) | ≤ 5 s; default = fanfare only |
| `raw-en/siren_intro.wav`, `raw-en/siren_unlock.wav` | en voice line variants | same specs |
| `raw-ko/siren.wav` | ko loop = the meme medley | 60.000 s seamless loop, 12 cues (below) |
| `values/sound.xml`, `values-ko/sound.xml` | `siren_intro_enabled`, `siren_unlock_enabled` (bool) | default true / ko false |

Format for all: WAV PCM 16-bit mono 44.1 kHz (MediaPlayer-safe, sample-accurate seek), peak ≈ −0.5 dBFS. Locales
without a `raw-<lang>/` file fall back to `raw/`.

**Cue rule (any loop ≥ 5 s):** the loop is built from 5.000 s slots; a word starts within 50 ms after every multiple of
5 s and the 50 ms before each multiple are silent, so a start at any cue never cuts a word. No word follows itself,
including across slots and across the loop seam. Gaps between words 0.12-0.35 s. The generator builds it
deterministically (fixed seed) from the takes folder; replacing takes = re-run the generator.

## Behaviour (code, not assets)
- Siren start: intro once (only if `siren_intro_enabled`) → loop (gapless). Settings preview plays the loop only.
- Loop start point: a random cue `k × 5000 ms`, `k` uniform in `0 until duration / 5000`; a loop shorter than 5 s
  (the default siren) always starts at 0. Every new siren / preview draws a new cue. The loop then repeats from 0
  (`isLooping`).
- Each step: playback speed + pitch fall linearly from 1.0 to 0.62 as `walked / total` goes 0 → 1 (`PlaybackParams`).
- Unlock (steps done only — not emergency, screen off, call or D1 exit): siren stops; if `siren_unlock_enabled`,
  `siren_unlock` plays once on the alarm stream under the same `AlarmVolumeGuard` baseline (a new siren or a stop cuts
  it); otherwise nothing plays and the alarm volume is restored at once. P4 is unchanged.

## iOS assets (`ios/Resources/`)
| File | Use |
|---|---|
| `siren.wav` | notification sound (≤ 30 s): whoop + loop ×3 |
| `siren_loop.wav` | walking-screen loop; `AVAudioPlayer.rate` follows walking progress (1.0 → 0.62) |
| `unlock_fanfare.wav` | played once when the walk completes |
iOS uses no voice lines yet (one bundle for all locales); the ko medley is Android-only for now (parity gap, accepted:
localized sound on iOS needs `*.lproj` variants later).
