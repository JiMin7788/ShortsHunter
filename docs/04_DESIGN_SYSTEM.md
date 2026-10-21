# 04 — Design System (Android + iOS)

One visual language for the app UI, the alert overlay and the iOS app. The rules below are binding.
Reviewers FAIL a module that violates them (major for a design-function mismatch, minor for a style slip).

## 1. Principles

1. **Design = function.** Every visible control performs exactly what its label says, and every feature is reachable
   from the UI. A control that cannot work on this device or API level is hidden, not disabled-forever
   (e.g. the language row below Android 13). No placeholder or "coming soon" items.
2. **Calm app, loud alert.** The app screens are calm (indigo brand, neutral surfaces). Only the alert overlay is loud
   (amber / red / flashing). Never use alert colors for decoration in the app.
3. **Positive reinforcement.** Leaving Shorts during the warning ("resisted") and siren-free days are shown in the
   success color. Failures (sirens, emergency unlocks) are shown neutrally, never as error-red in stats.
4. **Status first.** Home answers "am I protected right now?" before anything else.

## 2. Color tokens

Brand scheme (Material 3 roles). Dynamic color is **off** (D13: brand consistency across devices and iOS).
Defined once in `ui/theme/Color.kt` (Compose) and `ui/theme/BrandPalette.kt` (pure ARGB Ints for Views / overlay).
iOS mirrors the same hex values in `ios/.../Theme.swift`.

| Role | Light | Dark |
|---|---|---|
| primary / onPrimary | `#3F51B5` / `#FFFFFF` | `#BAC3FF` / `#08218A` |
| primaryContainer / onPrimaryContainer | `#DEE0FF` / `#00105C` | `#2A3A9E` / `#DEE0FF` |
| secondary (success) / onSecondary | `#2E7D32` / `#FFFFFF` | `#8BD48E` / `#00390A` |
| secondaryContainer / onSecondaryContainer | `#C8E6C9` / `#0A3D0E` | `#1B5E20` / `#C8E6C9` |
| tertiary (attention) / onTertiary | `#8A5100` / `#FFFFFF` | `#FFB95C` / `#4A2800` |
| tertiaryContainer / onTertiaryContainer | `#FFDDB3` / `#2C1600` | `#6A3C00` / `#FFDDB3` |
| error / onError | `#BA1A1A` / `#FFFFFF` | `#FFB4AB` / `#690005` |
| errorContainer / onErrorContainer | `#FFDAD6` / `#410002` | `#93000A` / `#FFDAD6` |
| background = surface / onSurface | `#FBF8FF` / `#1B1B21` | `#121318` / `#E4E1E9` |
| surfaceVariant / onSurfaceVariant | `#E3E1EC` / `#46464F` | `#46464F` / `#C7C5D0` |
| surfaceContainer (cards) | `#EFEDF4` | `#1F1F25` |
| outline / outlineVariant | `#767680` / `#C7C5D0` | `#90909A` / `#46464F` |
| surfaceContainerLowest / Low | `#FFFFFF` / `#F5F2FA` | `#0D0E13` / `#1B1B21` |
| surfaceContainerHigh / Highest (dialogs, menus) | `#EAE7EF` / `#E4E1E9` | `#2A292F` / `#34343A` |
| surfaceBright / surfaceDim | `#FBF8FF` / `#DBD9E0` | `#39393F` / `#121318` |
| inverseSurface / inverseOnSurface (snackbars) | `#303036` / `#F2EFF7` | `#E4E1E9` / `#303036` |
| inversePrimary / surfaceTint / scrim | `#BAC3FF` / `#3F51B5` / `#000000` | `#3F51B5` / `#BAC3FF` / `#000000` |

Alert palette (overlay, identical in light and dark because it is drawn over other apps; text is always white):

| Token | Value | Used for |
|---|---|---|
| `alertWarning` | `#B35C00` | Warning card (countdown) |
| `alertSiren` / `alertSirenFlash` | `#D32F2F` / `#6A0F0F` | Siren card, alternating every 500 ms |
| `alertSleep` | `#1A237E` | Sleep-window card |
| `alertInfo` | `#00695C` | Free-time (allowance) info card |
| `alertHint` | `#424242` | Steps-unavailable hint card |

Every Material 3 color role is set in both schemes (none may fall back to the baseline purple).
Because `secondary` means *success* (green), M3 components whose defaults use `secondary`/`secondaryContainer` for
neutral parts get explicit colors: sliders = filled track + thumb `primary`, empty track `surfaceVariant`, ticks
`onPrimary` / `onSurfaceVariant`; progress indicators = indicator `primary`, track `surfaceVariant` (FIX2 U1/U6).

Usage rules: status OK → `surfaceContainer` card + `secondary` check icon; status problem → `errorContainer`;
protection active hero → `primaryContainer`; protection off hero → `errorContainer`; stats "good" numbers →
`secondary`; charts → `primary` bars, today's bar `secondary` when 0 sirens else `primary`.

## 3. Typography

Material 3 default type scale on the system font (no bundled or downloaded fonts: P1, and CJK uses system fonts).
- Screen title: `headlineMedium` Bold. Section header: `titleMedium`, `primary` color.
- Hero numbers (stats tiles): `headlineSmall` SemiBold. Labels: `labelLarge`. Body: `bodyLarge` / captions `bodySmall` in `onSurfaceVariant`.
- Overlay: title 20 sp bold, body 16 sp, button 15 sp; all white.
- Never hard-code `sp` in Compose screens; use `MaterialTheme.typography`.
- Line breaking: body/label roles use `LineBreak.Paragraph` + `WordBreak.Phrase`, display/headline/title use
  `LineBreak.Heading`, so Korean/Japanese do not break inside words on API 33+ (FIX2 U3).

## 4. Spacing, shape, elevation

- Spacing scale (dp): 4, 8, 12, 16, 24, 32. Screen horizontal padding 16 (settings/stats) or 24 (home/onboarding hero screens). Vertical rhythm between cards 12.
- Shapes: small 8 dp (chips), medium 16 dp (cards), large 24 dp (hero card, overlay card).
- Cards: `Card` with `surfaceContainer` color, no elevation in the app; overlay card elevation 8 dp.
- Minimum touch target 48 dp.

## 5. Components (Compose, `ui/components/`) — use these, don't re-implement

| Component | Purpose |
|---|---|
| `ShortsHunterTheme { }` (`ui/theme/Theme.kt`) | Wraps every screen; light/dark from system |
| `AppTopBar(title, onBack?)` | Top app bar for secondary screens (Settings, Stats) with back arrow |
| `SectionHeader(text)` | Settings/Stats section title (divider + `titleMedium` primary) |
| `SwitchRow(label, checked, onCheckedChange, caption?)` | Boolean setting |
| `IntSliderRow(label, value, range, step, valueText, onCommit, withStepper?)` | Numeric setting; commits on release |
| `TimeRow(label, minuteOfDay, onPicked)` | 24 h time row; opens a Material 3 time picker dialog (`large` shape, `surfaceContainerHigh`, title = row label, Cancel / OK) |
| `NavRow(label, value?, onClick)` | Row that opens another screen or system setting (chevron) |
| `HeroStatusCard(active, title, body, onClick?)` | Home "protection" status |
| `StatusCard(label, value, ok, onClick?)` | Permission / setup item with check or warning icon |
| `StatTile(value, label, positive?)` | One number + label (stats grid) |
| `WeeklyBarChart(values, labels, highlightLast, contentDescription, valueLabels = emptyList())` | 7-day bars, Canvas, per-day value above each bar (FIX1 B7), accessible description |

`@Preview` functions follow the same rules as screens: sample text comes from string resources (no literals), so
`design_audit.sh` has no exceptions.

Icons: `material-icons-core` only (no extended icon artifact). Emoji are allowed only in the overlay siren title
and the streak tile (🔥), as in the existing copy.

## 6. Overlay card (Views, `effects/OverlayPresenter.kt`)

- Rounded (24 dp) card, 12 dp side margin, top margin = status-bar inset + 8 dp, elevation 8 dp, 20 dp padding.
- Background from the alert palette per model (§2). Siren flashes `alertSiren`/`alertSirenFlash` every 500 ms.
- Siren card shows a horizontal progress bar of steps walked (`total - remaining` / `total`); the presenter keeps
  `total` = the first `stepsRemaining` seen after entering the siren.
- Emergency button: outlined white (2 dp stroke, 20 dp radius), disabled state = 50 % alpha with the "none left" text.
- Touches outside the card are never consumed (P4); the window stays `WRAP_CONTENT` and not touch-modal.

## 7. App icon and launch

Adaptive icon (`mipmap-anydpi/ic_launcher.xml` + `ic_launcher_round.xml`; minSdk 26 makes the `-v26` qualifier obsolete): background `primary` `#3F51B5`;
foreground vector = white rounded "play" triangle inside a crosshair ring (the hunter); monochrome layer = same
foreground (themed icons, Android 13+). App theme `Theme.ShortsHunter` (light/dark window background =
`background` token, transparent system bars for edge-to-edge). The Android 12+ splash uses the adaptive icon on the
`background` color. iOS AppIcon uses the same artwork (1024 px PNG rendered from the vector).

## 8. Consistency audit (Reviewer / FINAL_V1)

Automated part: `bash tools/verify/design_audit.sh` (items 1-3, overlay palette, P1/P3 grep). The rest is manual.

1. No color literal (`Color(0x…)`, `Color.rgb`, `#…`) outside `ui/theme/**` and `BrandPalette.kt` (grep).
2. Every screen is wrapped by `ShortsHunterTheme`; secondary screens use `AppTopBar`; settings rows use §5 components.
3. Every string the user sees comes from resources (no literals in `Text(...)`), in all 5 locales.
4. For every `AppSettings` field there is exactly one control in Settings, and its label/caption matches its
   effect (spot-check against `AlertStateMachine` / service code).
5. Every stats number shown has a recording path in `StatsTracker` and a test.
6. Overlay states (Warning, Siren, Sleep, StepsUnavailableHint, AllowanceInfo) all use §6 styling.
7. iOS screens use the same copy keys, tokens and screen order (Home → Stats → Settings; onboarding steps).
8. Dark mode: no unreadable text (onX on X pairs only).
