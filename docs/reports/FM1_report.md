# FM1 Agent Report — attempt 1

Branch: `wave8/FM1` · Spec: `docs/modules/FIX7_MEDLEY.md` §FM1 · Binding: `docs/06_SOUND.md`, D6, D15, P4

## Files changed
- `app/src/main/java/com/shortshunter/app/effects/SirenPlayer.kt` — pure top-level `SIREN_CUE_MS` +
  `sirenStartOffsetMs(durationMs, random)`; `start()` seeks the prepared loop to a random cue (`seekToRandomCue`)
  before the intro is chained or anything starts; the intro is prepared only when `withIntro &&
  R.bool.siren_intro_enabled`; `playUnlock()` returns right after `stop()` when `R.bool.siren_unlock_enabled` is false;
  KDoc (class, `start`, `playUnlock`, `seekToRandomCue`, `restartLoop` "from 0, not a random cue", helper).
- `app/src/test/java/com/shortshunter/app/effects/SirenPlayerTest.kt` — 4 speed tests kept unchanged, 5 new
  `offset_*` tests, a `FakeRandom` (no mocking library).

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| 1 `sirenStartOffsetMs` + `SIREN_CUE_MS = 5000`: cues ≤ 1 (unknown / negative / < 10 s) → 0, else `nextInt(cues) × 5000` | `offset_isZeroForAtMostOneCueOrUnknownDuration` (0, 1, 4999, 5000, 9999, −1, `Int.MIN_VALUE` → 0, and no draw is made), `offset_twoCues_isZeroOr5000` (10000 → exactly {0, 5000}), `offset_medley_isACueMultipleAndReachesAllTwelveCues` (60000, 2000 draws of `Random(7)`: every value a multiple of 5000 in 0..55000, all 12 reached), `offset_partialLastSlotIsNeverAStart` (59999 → max 50000), `offset_drawsFromCueCount_lastAndFirstCue` (fake returning `cues − 1` → 55000 and `nextInt(12)` was called; returning 0 → 0) | PASS |
| 1 `start()`: after prepare, before chain/start, seek to the offset when > 0 with `seekTo(ms.toLong(), SEEK_CLOSEST)`; a throwing seek is logged, loop starts at 0; preview too; `restartLoop` stays at 0 | `start()` line 78 `seekToRandomCue(l)` runs after `prepared(R.raw.siren)` and before `prepareIntro(l)` (`setNextMediaPlayer`) and `.start()`; `seekToRandomCue` reads `l.duration` (prepared state), skips 0, catches `Exception` → `Log.w`, no state change; `AlertPreview` uses the same `SirenPlayer.start()` (withIntro = false) so it draws a cue too; `restartLoop` unchanged (`seekTo(0)`). Drawn on every `start()` from `Random.Default`, no memory (accepted in spec) | review + runtime |
| 2 Intro only when `withIntro && R.bool.siren_intro_enabled` | `start()` line 79-80 | review + runtime |
| 3 `playUnlock()` with `siren_unlock_enabled` false → `stop()` only: hold released (volume restored), no new hold, no volume change, no player | `playUnlock()` line 112-113: `stop()` (releases the siren hold → `AlarmVolumeGuard` restores) then `return` before `holdBaseline()` / `applyVolume()` / `prepared()`. True → unchanged path | review + runtime |
| 4 KDoc for 1-3 with a pointer to `docs/06_SOUND.md` / FIX7 | class KDoc, `start`, `playUnlock`, `seekToRandomCue`, `SIREN_CUE_MS`, `sirenStartOffsetMs` | PASS |
| 5 Tests as listed, speed tests kept | `SirenPlayerTest`: 9 tests (4 speed unchanged + 5 offset) | PASS |
| 6 Runtime rows | below (for the Lead to copy into `CLAUDE_CODE_TODO.md`) | runtime |

### MediaPlayer review notes
- `seekTo(long, int)` is API 26 = minSdk 26 (lint clean). `seekTo` is legal in the Prepared state; MediaPlayer
  serialises the following `start()` after the seek, and WAV PCM seeks sample-accurately (06 format rule), so with
  the cue rule (50 ms silence before each multiple of 5 s) a start never cuts a word.
- The seek happens before `setNextMediaPlayer`, so a chained loop (a locale with an intro and a ≥ 10 s loop — none
  today) also starts from the drawn cue; today every intro locale has the 1-3 s default loop → offset 0 → no seek.
- No new players, listeners or hold paths: the release/hold invariants of FS1 are unchanged. The flag-false
  `playUnlock()` leaves `holdsBaseline` false and all player fields null (set by `stop()`), so a later `start()` /
  `stop()` behaves exactly as after a normal stop.
- `isLooping` repeats the loop from 0 (06 Behaviour), not from the drawn cue — as specified.
- P1-P4: no network, no screen text, no UI actions; P4 stop paths (`stop()` from the service) untouched.

## Verify
- command: `bash tools/verify/local_verify.sh` (Git Bash, worktree root)
```
== unit tests: 443/443 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 1m 17s
```
- `python tools/verify/l10n_check.py --strict-identical` → `164 translatable keys, locales ko,ja,b+zh+Hans,b+zh+Hant:
  0 errors, 0 warnings` (no strings changed).

## Design system checklist (04 §8, items that apply)
- n/a (no UI).

## Localization checklist (05 §2-§3, if strings changed)
- keys added (en + ko): none. Per-locale behaviour comes from the Lead's `res/values*/sound.xml` bools and
  `res/raw-ko/siren.wav`.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- MediaPlayer seek / flag wiring on a device (rows below). Not appended to `CLAUDE_CODE_TODO.md` by me: the spec
  (item 6) assigns that to the Lead and the file is outside my ownership.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- FM1-R1 ko: alert → the siren starts directly with the meme medley (no whoop, no intro voice), at a different word
  on each new siren (repeat 3-4 alerts); it keeps looping past 60 s; it slows / drops in pitch while walking.
- FM1-R2 ko: steps done → silence (no fanfare, no voice), alarm volume back to the user's level at once.
- FM1-R3 ko: Settings → sound preview → 3 s of medley starting from a random cue (repeat: different starts); alarm
  volume restored after.
- FM1-R4 en: voice intro + siren loop from the start + fanfare/voice at unlock, as before FIX7.
- FM1-R5 ja: whoop + siren + fanfare, as before.
- FM1-R6 any locale (ko first): emergency, screen off and an incoming call still stop the siren at once (P4); volume
  restored.

## Open questions / assumptions
- Assumed `getBoolean` on the two Lead-owned bools cannot fail (both defined in `values/`), so it is not wrapped.
- Seek failures are caught as `Exception` (not only `IllegalStateException`), matching `applySpeed`; "logged and
  starts at 0" per spec.

## blocked_by
- none

## contract_change_request
- none
