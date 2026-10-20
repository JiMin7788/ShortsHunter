#!/usr/bin/env bash
# Design-system audit (docs/04_DESIGN_SYSTEM.md §8, automatable items). Usage: tools/verify/design_audit.sh
# Prints findings; exit 1 if any ERROR.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SRC="$ROOT/app/src/main/java/com/shortshunter/app"
rc=0
err() { echo "ERROR: $*"; rc=1; }

# 1. Color literals outside ui/theme/** and BrandPalette.kt
hits=$(grep -rnE 'Color\(0x|Color\.rgb\(|Color\.argb\(|Color\.parseColor\(|0xFF[0-9A-Fa-f]{6}' "$SRC" \
  --include=*.kt | grep -v '/ui/theme/' || true)
[ -n "$hits" ] && err "color literal outside ui/theme:" && echo "$hits"

# 2. MaterialTheme root outside ShortsHunterTheme
hits=$(grep -rnE '^\s*MaterialTheme\s*[({]' "$SRC" --include=*.kt | grep -v '/ui/theme/' || true)
[ -n "$hits" ] && err "MaterialTheme used directly (wrap with ShortsHunterTheme):" && echo "$hits"

# 3. Hard-coded user-facing text in Compose
hits=$(grep -rnE '\bText\(\s*"[^"]*[A-Za-z가-힣]' "$SRC/ui" "$SRC/MainActivity.kt" --include=*.kt 2>/dev/null || true)
[ -n "$hits" ] && err "hard-coded Text(\"...\"):" && echo "$hits"
hits=$(grep -rnE '(contentDescription|label|title)\s*=\s*"[^"]*[A-Za-z가-힣]' "$SRC/ui" --include=*.kt 2>/dev/null | grep -v '@Preview' || true)
[ -n "$hits" ] && err "hard-coded description/label:" && echo "$hits"

# 4. Hard-coded sp in screens (components/theme may define sizes)
hits=$(grep -rnE '[0-9]+(\.[0-9]+)?\.sp\b' "$SRC/ui" --include=*.kt 2>/dev/null | grep -vE '/ui/(theme|components)/' || true)
[ -n "$hits" ] && err "hard-coded .sp in screens (use MaterialTheme.typography):" && echo "$hits"

# 5. Every screen wrapped by the theme (MainActivity uses ShortsHunterTheme)
grep -q 'ShortsHunterTheme' "$SRC/MainActivity.kt" 2>/dev/null || err "MainActivity does not use ShortsHunterTheme"

# 6. Overlay uses BrandPalette (no local color constants)
if grep -nE 'Color\.rgb|0xFF' "$SRC/effects/OverlayPresenter.kt" >/dev/null 2>&1; then
  err "OverlayPresenter defines colors locally (use BrandPalette)"
fi

# 7. Info: P1/P3 quick grep (also a Reviewer item)
grep -rnE 'android.permission.INTERNET|performAction\(|dispatchGesture\(|performGlobalAction\(' "$ROOT/app/src/main" && err "P1/P3 violation"

[ $rc -eq 0 ] && echo "== design audit: clean" || echo "== design audit: FAIL"
exit $rc
