#!/usr/bin/env bash
# Local verification (real Gradle). Replaces the sandbox-only verify.sh for waves 4+.
# Usage: tools/verify/local_verify.sh [gradle tasks...]
#   default tasks: testDebugUnitTest assembleDebug lintDebug
# Works in Git Bash on Windows and on POSIX. Safe to run from a git worktree (creates local.properties if missing).
# Prints a summary: unit tests (passed/total), lint errors/warnings, Kotlin warnings, BUILD result.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT" || exit 2

# JDK: Gradle 8.11.1 runs on JDK 17-23 only. Prefer an explicit JDK 21 under ~/.jdks.
java_major() { "$1/bin/java" -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/'; }
if [ -z "${JAVA_HOME:-}" ] || ! [[ "$(java_major "$JAVA_HOME" 2>/dev/null)" =~ ^(17|21)$ ]]; then
  for d in "${USERPROFILE:-$HOME}"/.jdks/jdk-21* "${USERPROFILE:-$HOME}"/.jdks/jdk-17*; do
    [ -x "$d/bin/java" ] || [ -x "$d/bin/java.exe" ] && { export JAVA_HOME="$d"; break; }
  done
fi
echo "== JAVA_HOME=${JAVA_HOME:-<unset>}"

# Android SDK: local.properties is gitignored, so worktrees need their own copy.
if [ ! -f local.properties ]; then
  SDK="${ANDROID_HOME:-${LOCALAPPDATA:-}/Android/Sdk}"
  SDK="${SDK//\\//}"
  if [ -d "$SDK" ]; then
    echo "sdk.dir=${SDK/:/\\:}" > local.properties
    echo "== created local.properties (sdk.dir=$SDK)"
  else
    echo "!! no local.properties and no SDK at $SDK"; exit 2
  fi
fi

TASKS=("$@"); [ ${#TASKS[@]} -eq 0 ] && TASKS=(testDebugUnitTest assembleDebug lintDebug)
LOG="$ROOT/build/local_verify.log"; mkdir -p "$ROOT/build"
# Drop stale reports so the summary reflects this run only.
rm -rf app/build/test-results/testDebugUnitTest app/build/reports/lint-results-debug.*
GW=./gradlew; [ -f gradlew.bat ] && [ -n "${WINDIR:-}" ] && GW=./gradlew.bat
echo "== gradlew ${TASKS[*]}"
"$GW" --console=plain "${TASKS[@]}" > "$LOG" 2>&1; rc=$?
# Windows: a Gradle daemon can keep lint's migrated jars open ("FileSystemException ... lint-cache").
# Stop daemons, drop the lint cache and retry once.
if [ $rc -ne 0 ] && grep -q 'lint-cache' "$LOG"; then
  echo "== lint-cache lock detected: stopping daemons and retrying once"
  "$GW" --stop > /dev/null 2>&1; sleep 3; rm -rf app/build/intermediates/lint-cache
  "$GW" --console=plain "${TASKS[@]}" > "$LOG" 2>&1; rc=$?
fi

# ---- summary ----
PY="$(command -v python3 || command -v python)"
"$PY" - "$ROOT" <<'EOF'
import glob, re, sys, os
root = sys.argv[1]
t = f = e = s = 0
for p in glob.glob(os.path.join(root, 'app/build/test-results/testDebugUnitTest/*.xml')):
    h = open(p, encoding='utf-8').read(800)
    m = re.search(r'tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"', h)
    if m: t += int(m[1]); s += int(m[2]); f += int(m[3]); e += int(m[4])
print(f"== unit tests: {t - f - e - s}/{t} passed, {f} failures, {e} errors, {s} skipped")
lint = os.path.join(root, 'app/build/reports/lint-results-debug.txt')
if os.path.exists(lint):
    last = [l for l in open(lint, encoding='utf-8').read().splitlines() if l.strip()]
    print("== lint: " + (last[-1] if last else "?"))
EOF
echo "== kotlin warnings: $(grep -cE '^w: ' "$LOG")"; grep -E '^w: ' "$LOG" | head -20
grep -E '^e: |FAILED|What went wrong' -A3 "$LOG" | head -40
grep -E '^BUILD (SUCCESSFUL|FAILED)' "$LOG" || echo "BUILD ? (see $LOG)"
exit $rc
