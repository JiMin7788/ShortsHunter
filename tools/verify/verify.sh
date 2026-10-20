#!/usr/bin/env bash
# Sandbox verification (no Gradle/Maven). Real verification = `./gradlew testDebugUnitTest assembleDebug` locally.
#   tier "pure"   : main sources with no android/androidx/kotlinx imports + all app/src/test, run tests via JUnit shim
#   tier "android": pure + main sources importing android.* only (no androidx/kotlinx), compiled vs android.jar (API 35)
# Files importing androidx.* or kotlinx.* cannot be verified here -> listed as UNVERIFIED.
# Usage: tools/verify/verify.sh [pure|android|all]   (default all)
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
KC="${KOTLINC:-/opt/tc/kotlinc/bin/kotlinc}"
KT="${KOTLIN:-/opt/tc/kotlinc/bin/kotlin}"
AJAR="${ANDROID_JAR:-/opt/tc/ap/android-35/android.jar}"
OUT="${VERIFY_OUT:-/tmp/sh-verify}"
MODE="${1:-all}"
# Prefer a real JUnit 4.13.2 jar when present (e.g. bundled with a local Gradle distribution); else the shim.
RJ="${JUNIT_JAR:-$(ls /opt/gradle-*/lib/junit-4.13.2.jar 2>/dev/null | head -1)}"
RH="${HAMCREST_JAR:-$(ls /opt/gradle-*/lib/hamcrest-core-1.3.jar 2>/dev/null | head -1)}"
KSTD="$(dirname "$KC")/../lib/kotlin-stdlib.jar"
MAIN="$ROOT/app/src/main/java"
TEST="$ROOT/app/src/test/java"
rm -rf "$OUT" && mkdir -p "$OUT"

pure=(); andr=(); unver=()
while IFS= read -r f; do
  if grep -qE '^import (androidx|kotlinx)\.' "$f"; then unver+=("$f")
  elif grep -qE '^import android\.|R\.(raw|string|xml|drawable)\.' "$f"; then andr+=("$f")
  else pure+=("$f"); fi
done < <(find "$MAIN" -name '*.kt' | sort)
tests=(); [ -d "$TEST" ] && while IFS= read -r f; do tests+=("$f"); done < <(find "$TEST" -name '*.kt' | sort)

rc=0
if [[ "$MODE" == pure || "$MODE" == all ]]; then
  echo "== pure tier: ${#pure[@]} main, ${#tests[@]} test files"
  if [ -n "$RJ" ] && [ -n "$RH" ]; then echo "   (real JUnit: $RJ)"; CMP=(-cp "$RJ"); else CMP=("$ROOT/tools/verify/junit-shim/"*.kt); fi
  if "$KC" -nowarn -d "$OUT/pure" "${CMP[@]}" "${pure[@]}" "${tests[@]}" 2>"$OUT/pure.log"; then
    classes=$(cd "$OUT/pure" && find . -name '*Test.class' ! -name '*$*' ! -path './org/junit/*' | sed 's|^\./||; s|\.class$||; s|/|.|g' | sort)
    if [ -z "$classes" ]; then echo "no tests"
    elif [ -n "$RJ" ] && [ -n "$RH" ]; then java -cp "$OUT/pure:$RJ:$RH:$KSTD" org.junit.runner.JUnitCore $classes > "$OUT/junit.log" 2>&1 || rc=1; grep -E '^(OK|Tests run|FAILURES)' "$OUT/junit.log"; grep -A3 -E '^[0-9]+\) ' "$OUT/junit.log" | head -40
    else "$KT" -cp "$OUT/pure" RunnerKt $classes || rc=1; fi
  else echo "PURE COMPILE FAILED"; grep -E 'error:' "$OUT/pure.log" | head -40; rc=1; fi
fi
if [[ "$MODE" == android || "$MODE" == all ]]; then
  echo "== android tier: ${#andr[@]} files vs $(basename "$(dirname "$AJAR")")"
  python3 "$ROOT/tools/verify/gen_r.py" "$ROOT/app/src/main/res" "$OUT/gen/R.kt" com.shortshunter.app
  if [ ${#andr[@]} -gt 0 ]; then
    if "$KC" -nowarn -cp "$AJAR" -d "$OUT/android" "$OUT/gen/R.kt" "${pure[@]}" "${andr[@]}" 2>"$OUT/android.log"; then echo "ANDROID COMPILE OK"
    else echo "ANDROID COMPILE FAILED"; grep -E 'error:' "$OUT/android.log" | head -40; rc=1; fi
  fi
fi
echo "== UNVERIFIED here (androidx/kotlinx): ${#unver[@]}"; for f in "${unver[@]}"; do echo "  ${f#$ROOT/}"; done
exit $rc
