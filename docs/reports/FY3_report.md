# FY3 Agent Report — attempt 1 (FIX2, app UI)

Branch: `fix2/FY3` · Source: `docs/reports/RUNTIME_EMULATOR_report.md` §4 U6 (`c1_onb1_light.png`) and the M3-default
audit asked for by the Lead (04 §1.3 / §2: green = success only).

## Files changed
- `app/src/main/java/com/shortshunter/app/ui/onboarding/OnboardingScreen.kt` — the step `LinearProgressIndicator` now
  sets `color = colorScheme.primary`, `trackColor = colorScheme.surfaceVariant`, `drawStopIndicator = {}`
  (the default 4 dp track gap stays).
- `CLAUDE_CODE_TODO.md` — one device row (visual check, light + dark).

## U6 — onboarding progress
- Cause: material3 1.3.1 (BOM 2024.12.01) `ProgressIndicatorTokens.TrackColor = SecondaryContainer`, which is
  `#C8E6C9` light green in our scheme, so the track read as "success". The M3 1.3 stop dot is drawn at the track end in
  the indicator color.
- Fix: indicator `primary` (same as before, now explicit), track neutral `surfaceVariant` (`#E3E1EC` light / `#46464F`
  dark; `primary #BAC3FF` on `#46464F` stays readable in dark). Stop dot dropped: 04 defines no stop indicator, the
  overlay siren progress bar (04 §6) and the iOS `ProgressView` have none, and the "n / 5" label above the bar already
  marks the end.

## M3 default audit (components used directly in M17 screens)
Checked against the material3 1.3.1 token classes in the Gradle cache (`javap` of `tokens/*Tokens`; secondary-token
readers searched in the non-token classes).

| Component (where) | Default colors (1.3.1 tokens) | Secondary? | Action |
|---|---|---|---|
| `LinearProgressIndicator` (onboarding) | indicator Primary, **track SecondaryContainer**, stop Primary | yes (track) | fixed (above) |
| `Button` filled (onboarding Next/Get started/consent/grant/battery, Settings preview) | container Primary, label OnPrimary; disabled OnSurface 12 % / 38 % | no | none |
| `OutlinedButton` (onboarding "Allow in app settings") | label Primary, outline Outline; disabled OnSurface | no | none |
| `TextButton` (onboarding Back) | label Primary; disabled OnSurface | no | none |
| `Scaffold` (Settings, Stats) | container `background`, content `onBackground` | no | none |
| `Surface` (MainActivity) | color set explicitly to `background` | no | none |
| `Text` | `LocalContentColor` (onSurface / caller colors) | no | none |
| Dialogs, NavigationBar, chips, FAB, tonal buttons, snackbars | not used in M17 screens | — | none |

Components reached through `ui/components/**` (owned by FY2; checked, not edited):
- `Switch` (`SwitchRow`): selected track Primary / handle OnPrimary; unselected track set to `surfaceVariant`. The
  `SwitchTokens.FocusIndicatorColor = Secondary` token is not read by any material3 1.3.1 class (no
  `getFocusIndicatorColor` caller), so no green. OK.
- `Slider` (`IntSliderRow`): default inactive track **SecondaryContainer**, but every enabled color is set explicitly
  (thumb/active Primary, inactive PrimaryContainer, ticks). The 1.3.1 slider reads no stop-indicator token. Disabled
  colors are defaults (OnSurface), and the rows are never disabled. The dark-mode contrast note U1 is FY2's.
- `Card` (`StatusCard`, `HeroStatusCard`, `StatTile`): containers set explicitly (surfaceContainer / errorContainer /
  primaryContainer). `FilledCardTokens.FocusIndicatorColor = Secondary` is not read either. OK.
- `TopAppBar` (`AppTopBar`): Surface / SurfaceContainer on scroll, icons OnSurface. OK. `IconButton`: OnSurfaceVariant /
  Primary. OK. `HorizontalDivider` (`SectionHeader`): OutlineVariant. OK.
- Framework `TimePickerDialog` (`TimeRow`): uses the app theme accent (indigo), see U5. Not M3, FY2 scope.
- Intended green: `StatTile(positive = true)` and today's bar in `WeeklyBarChart` use `secondary` by design (04 §1.3).

Result: the only secondary default that showed in an M17 screen was the onboarding progress track.

## Acceptance → evidence
| Item | Evidence | Status |
|---|---|---|
| U6 brand-colored progress, neutral track, no stop dot | `OnboardingScreen.kt` explicit `color` / `trackColor` / `drawStopIndicator`; visual check is runtime-only (TODO row) | done |
| Audit of M3 defaults in M17 screens | table above | done |

## Verify
- `bash tools/verify/local_verify.sh`: `== unit tests: 311/311 passed, 0 failures, 0 errors, 0 skipped` ·
  `== lint: 0 errors, 5 warnings` (2 AndroidGradlePluginVersion + 3 GradleDependency version notices only; current
  main reports 5, not 7) · `== kotlin warnings: 0` · `BUILD SUCCESSFUL in 29s`
- `python tools/verify/l10n_check.py --strict-identical`: 160 keys, 0 errors, 0 warnings (no string changes)
- `bash tools/verify/design_audit.sh`: `== design audit: clean`

## Runtime plan rows (FX5 / M18)
- Onboarding step bar, light + dark: indigo progress segment on a neutral gray track, no green, no end dot; it grows
  1/5 → 5/5 with Next / Back.

## Open questions / assumptions
- I kept the default 4 dp gap between the progress segment and the track; it carries no color meaning. Passing
  `gapSize = 0.dp` would match the overlay/iOS bars exactly, if the Lead prefers that.
- No unit test: the change is color arguments only (visual).

## blocked_by
- none

## contract_change_request
- none
