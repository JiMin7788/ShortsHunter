# FIX7 — ko alarm = meme-voice medley (human request 2026-10-23)

Source: the human (sound direction session 2026-10-23): for Korean, replace the siren with a medley of meme reactions
("엄." / "아 예?" / "아니요아니요아니요아니요" / "요이" / "GR" / "티원~") recorded by the human and voice-converted;
no siren tone, no intro, no unlock fanfare ("the embarrassment ending is the reward"); a 60 s loop that starts at a
different point every time and loops forever. Other locales unchanged (foreign medleys later, separately).
D15 revised (not a D1-D7 / P1-P4 change). Binding: `docs/06_SOUND.md` (asset contract, cue rule, behaviour).

## Lead already did (do not edit)
`tools/sound/generate_sounds.py` (ko medley builder), `tools/sound/voice/ko_medley/*.wav`, `res/raw-ko/siren.wav`
(60.000 s, 12 cues), removed `res/raw-ko/siren_{intro,unlock}.wav` + `tools/sound/voice/ko_{intro,unlock}.wav`,
`res/values/sound.xml` + `res/values-ko/sound.xml` (`siren_intro_enabled`, `siren_unlock_enabled`), docs 00 D15 / 06.

## FM1 — M05/M19 re-assigned: `effects/SirenPlayer.kt`, `effects/SirenPlayerTest.kt` (nothing else)
1. Random cue start: pure top-level helper `internal fun sirenStartOffsetMs(durationMs: Int, random: Random): Int`
   (`kotlin.random.Random`) + `internal const val SIREN_CUE_MS = 5000`: cues = `durationMs / SIREN_CUE_MS`;
   cues ≤ 1 (incl. unknown / negative duration, any loop < 10 s) → 0; else `random.nextInt(cues) * SIREN_CUE_MS`.
   In `start()`: after the loop player is prepared and before it is chained or started, seek it to
   `sirenStartOffsetMs(l.duration, Random.Default)` when > 0 (`seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)`; a
   throwing seek is logged and the loop starts at 0). Applies to the service siren and the settings preview alike.
   `restartLoop` (safety net) keeps restarting from 0.
2. Intro switch: the intro is prepared only when `withIntro && resources.getBoolean(R.bool.siren_intro_enabled)`.
3. Unlock switch: `playUnlock()` when `R.bool.siren_unlock_enabled` is false → `stop()` only (siren stops, its hold is
   released so the alarm volume is restored); no new hold, no volume change, no player. True → as today.
4. KDoc (class + changed functions): describe 1-3 with a pointer to `docs/06_SOUND.md` / FIX7.
5. Tests (`SirenPlayerTest`, keep the speed tests): offset helper — duration < 10000 (0, 1, 4999, 5000, 9999), −1,
   `Int.MIN_VALUE` → 0; 10000 → {0, 5000}; 60000 → always a multiple of 5000 in 0..55000 and every one of the 12 cues
   reached over 2000 draws of a seeded `Random(…)`; 59999 → max 50000; a fake `Random` returning `cues − 1` gives the
   last cue, returning 0 gives 0. MediaPlayer / resource wiring: by review (state in the report).
6. Runtime rows (report + `CLAUDE_CODE_TODO.md` by the Lead): ko — the siren starts with the medley (no whoop) at a
   different point on each new siren, loops past 60 s, slows while walking, steps done → silence, no fanfare, alarm
   volume restored; settings preview in ko → 3 s of medley from a random cue; en → voice intro + siren from 0 +
   fanfare/voice as before; ja → whoop + siren + fanfare; emergency / screen off / call still stop at once (P4).

Accepted: the cue start is chosen on every `start()`; a re-start after a stop draws a new cue (no memory of the last).
Gate: `bash tools/verify/local_verify.sh` green. Report: `docs/reports/FM1_report.md`.
