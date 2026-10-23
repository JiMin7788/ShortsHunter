#!/usr/bin/env bash
# Google Play phone screenshots for the 5 listing locales, captured on the EMULATOR (never a phone).
#
# Usage (repo root, emulator already booted):
#   bash tools/store/capture_screenshots.sh
# Env overrides:
#   SERIAL   adb serial of the emulator (default emulator-5554; must be an emulator)
#   APP_APK  APK to install (default app/build/outputs/apk/debug/app-debug.apk; build it with ./gradlew assembleDebug)
#   TARGET   short-form screen for shot 02 (default: fake YouTube Shorts if the fake is installable, else fake Reels)
#   ADB      adb binary (default: adb on PATH, else $ANDROID_HOME / %LOCALAPPDATA% SDK platform-tools)
#
# Output: build/store/screenshots/<ko|en|ja|zh-Hans|zh-Hant>/0N_<name>.png, 1080x1920 (9:16, Play: 320-3840 px per
# side, long side <= 2x short side). Shots: 01 onboarding accessibility disclosure, 02 warning overlay over a fake
# short-form screen, 03 Home, 04 Stats, 05 Settings. No siren shot: the emulator has no step detector, so staying past
# the warning shows the E6 hint instead of the siren (tools/runtime/README.md "Limits").
#
# What it does to the emulator (restored on exit): System UI demo mode (12:00, full battery/wifi, no
# notification icons), airplane mode (offline: UMP fails, so no ad is requested and the banner slot collapses: no
# test-ad label), display 1080x1920 @ 420 dpi, light theme, and a daytime time zone when the local hour falls in the
# app's default sleep window (23:00-07:00, where a Sleep card replaces the warning). App data is CLEARED (pm clear):
# Stats come from real warning -> leave cycles run on the fake target, not from fabricated files.
# Left in place on purpose: the installed APKs (app + fake targets), the cleared app data and the
# ACTIVITY_RECOGNITION grant (a fresh install needs them again anyway).
# Never runs `uiautomator dump` while a warning can be on screen (it unbinds the accessibility service); dumps are used
# only for Home -> Stats / Settings navigation after every overlay shot is done.
# Fake targets: tools/runtime/fake-targets (build there with ./gradlew assembleDebug). On Google-APIs images the real
# YouTube is a system app, so the fake YouTube cannot be installed (signature) and shot 02 uses the fake Reels screen.
set -euo pipefail
# Git Bash (Windows): keep device paths like /sdcard/... from being rewritten into Windows paths.
export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*'

cd "$(dirname "$0")/../.."
ROOT=$(pwd)

SERIAL=${SERIAL:-emulator-5554}
PKG=com.shortshunter.app
SERVICE=$PKG/$PKG.detect.ShortsHunterService
APP_APK=${APP_APK:-$ROOT/app/build/outputs/apk/debug/app-debug.apk}
FAKES=$ROOT/tools/runtime/fake-targets
OUT=$ROOT/build/store/screenshots
SIZE=1080x1920
DENSITY=420
# Listing locale dir -> per-app locale tag (zh-CN resolves to values-b+zh+Hans, zh-TW to values-b+zh+Hant).
LOCALES=(ko en ja zh-Hans zh-Hant)
declare -A TAG=([ko]=ko [en]=en [ja]=ja [zh-Hans]=zh-CN [zh-Hant]=zh-TW)
# Next / Get started button of onboarding (bottom-right) at 1080x1920 @ 420 dpi.
NEXT_X=960
NEXT_Y=1731

log() { printf '[capture] %s\n' "$*"; }
die() { printf '[capture] ERROR: %s\n' "$*" >&2; exit 1; }

if [ -z "${ADB:-}" ]; then
    if command -v adb >/dev/null 2>&1; then ADB=adb
    else
        for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "${LOCALAPPDATA:-}/Android/Sdk" "$HOME/Library/Android/sdk"; do
            for exe in adb adb.exe; do
                [ -n "$sdk" ] && [ -x "$sdk/platform-tools/$exe" ] && ADB="$sdk/platform-tools/$exe" && break 2
            done
        done
    fi
fi
[ -n "${ADB:-}" ] || die "adb not found (set ADB)"

ad() { "$ADB" -s "$SERIAL" "$@"; }
# Host file for adb: a Windows path under Git Bash (path conversion is off above), unchanged elsewhere.
host() { if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi; }
install_apk() { ad install -r "$(host "$1")"; }
sh_() { "$ADB" -s "$SERIAL" shell "$@" | tr -d '\r'; }
now_ms() { date +%s%3N; }

# ---------- preflight ----------
[[ "$SERIAL" == emulator-* ]] || die "SERIAL=$SERIAL is not an emulator serial; this script never targets a phone"
[ "$(ad get-state 2>/dev/null)" = device ] || die "$SERIAL is not online (boot the AVD first)"
[ "$(sh_ getprop ro.kernel.qemu)" = 1 ] || [ "$(sh_ getprop ro.boot.qemu)" = 1 ] || die "$SERIAL is not an emulator"
[ "$(sh_ getprop sys.boot_completed)" = 1 ] || die "$SERIAL has not finished booting"
[ -f "$APP_APK" ] || die "missing $APP_APK (run ./gradlew assembleDebug with JAVA_HOME set)"
for f in instagram tiktok; do
    [ -f "$FAKES/$f/build/outputs/apk/debug/$f-debug.apk" ] || die "missing fake target $f (cd $FAKES && ./gradlew assembleDebug)"
done

# ---------- save device state, restore on exit ----------
PREV_SIZE=$(sh_ wm size | sed -n 's/^Override size: //p')
PREV_DENSITY=$(sh_ wm density | sed -n 's/^Override density: //p')
PREV_AIRPLANE=$(sh_ settings get global airplane_mode_on)
PREV_TZ=$(sh_ getprop persist.sys.timezone)
PREV_NIGHT=$(sh_ cmd uimode night | sed -n 's/^Night mode: //p')
PREV_DEMO_ALLOWED=$(sh_ settings get global sysui_demo_allowed)
PREV_A11Y=$(sh_ settings get secure enabled_accessibility_services)
PREV_A11Y_ON=$(sh_ settings get secure accessibility_enabled)

demo() { sh_ am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }

restore() {
    set +e
    log "restoring emulator state"
    demo exit
    [ "$PREV_DEMO_ALLOWED" = null ] && PREV_DEMO_ALLOWED=0
    sh_ settings put global sysui_demo_allowed "$PREV_DEMO_ALLOWED"
    if [ -n "$PREV_SIZE" ]; then sh_ wm size "$PREV_SIZE"; else sh_ wm size reset; fi
    if [ -n "$PREV_DENSITY" ]; then sh_ wm density "$PREV_DENSITY"; else sh_ wm density reset; fi
    [ "$PREV_AIRPLANE" = 1 ] || sh_ cmd connectivity airplane-mode disable
    [ -n "$PREV_TZ" ] && [ "$(sh_ getprop persist.sys.timezone)" != "$PREV_TZ" ] && sh_ cmd alarm set-timezone "$PREV_TZ"
    [ -n "$PREV_NIGHT" ] && sh_ cmd uimode night "$PREV_NIGHT" >/dev/null
    if [ "$PREV_A11Y" = null ] || [ -z "$PREV_A11Y" ]; then sh_ settings delete secure enabled_accessibility_services >/dev/null
    else sh_ settings put secure enabled_accessibility_services "$PREV_A11Y"; fi
    if [ "$PREV_A11Y_ON" = null ]; then sh_ settings delete secure accessibility_enabled >/dev/null
    else sh_ settings put secure accessibility_enabled "$PREV_A11Y_ON"; fi
    sh_ dumpsys deviceidle whitelist -"$PKG" >/dev/null
    sh_ cmd locale set-app-locales "$PKG" --locales "" >/dev/null
}
trap restore EXIT

# ---------- install ----------
log "installing $APP_APK and fake targets"
install_apk "$APP_APK" >/dev/null
for f in instagram tiktok; do install_apk "$FAKES/$f/build/outputs/apk/debug/$f-debug.apk" >/dev/null; done
YT_APK=$FAKES/youtube/build/outputs/apk/debug/youtube-debug.apk
if [ -z "${TARGET:-}" ]; then
    TARGET=com.instagram.android/.ReelsActivity
    if [ -f "$YT_APK" ] && install_apk "$YT_APK" >/dev/null 2>&1; then
        TARGET=com.google.android.youtube/.ShortsActivity
    else
        log "fake YouTube not installable (real YouTube is a system app here): shot 02 uses the fake Reels screen"
    fi
fi
log "short-form target for shot 02: $TARGET"
TARGET_PKG=${TARGET%%/*}

# ---------- demo state ----------
log "demo mode, airplane mode, $SIZE @ $DENSITY dpi, light theme"
sh_ input keyevent KEYCODE_WAKEUP
sh_ wm dismiss-keyguard >/dev/null 2>&1 || true
sh_ cmd statusbar collapse >/dev/null 2>&1 || true
sh_ cmd connectivity airplane-mode enable
sh_ cmd uimode night no >/dev/null
sh_ wm size "$SIZE"
sh_ wm density "$DENSITY"
sh_ settings put global sysui_demo_allowed 1
demo enter
demo clock -e hhmm 1200
demo battery -e level 100 -e plugged false -e powersave false
demo network -e wifi show -e level 4 -e fully true -e mobile show -e datatype none -e level 4 -e airplane hide
demo notifications -e visible false
demo status -e volume hide -e bluetooth hide -e location hide -e alarm hide -e zen hide -e mute hide \
    -e speakerphone hide -e cast hide -e hotspot hide -e eri hide -e tty hide

# The default sleep window (23:00-07:00) turns the warning into the Sleep card: move to a zone where it is ~12:00.
hour=$(sh_ date +%H); hour=$((10#$hour))
if [ "$hour" -ge 22 ] || [ "$hour" -lt 8 ]; then
    utc=$(sh_ date -u +%H); utc=$((10#$utc))
    off=$(( 12 - utc )); [ "$off" -gt 14 ] && off=$((off - 24)); [ "$off" -lt -12 ] && off=$((off + 24))
    if [ "$off" -gt 0 ]; then tz="Etc/GMT-$off"; elif [ "$off" -lt 0 ]; then tz="Etc/GMT+$(( -off ))"; else tz=Etc/GMT; fi
    log "local hour $hour is in the sleep window: time zone -> $tz for this run"
    sh_ cmd alarm set-timezone "$tz"
fi

# ---------- fresh app ----------
log "clearing app data, granting harness permissions, enabling the accessibility service"
sh_ am force-stop "$TARGET_PKG"
sh_ pm clear "$PKG" >/dev/null
sh_ pm grant "$PKG" android.permission.ACTIVITY_RECOGNITION
sh_ dumpsys deviceidle whitelist +"$PKG" >/dev/null
sh_ settings put secure enabled_accessibility_services "$SERVICE"
sh_ settings put secure accessibility_enabled 1

# Capture first, then match: `grep -q` exiting early would SIGPIPE the producer and fail the pipeline (pipefail).
service_bound() { local out; out=$(sh_ dumpsys accessibility); [[ $(grep -A2 "Bound services:" <<<"$out") == *"Service[label="* ]]; }
wait_service() {
    for _ in $(seq 1 40); do service_bound && return 0; sleep 0.5; done
    die "accessibility service did not bind"
}
overlay_up() { local out; out=$(sh_ dumpsys window windows); grep -q "package=$PKG appop=CREATE_ACCESSIBILITY_OVERLAY" <<<"$out"; }
set_locale() {
    sh_ cmd locale set-app-locales "$PKG" --locales "$1"
    [ "$(sh_ cmd locale get-app-locales "$PKG")" = "Locales for $PKG for user 0 are [$1]" ] || die "locale $1 not applied"
}
shot() { # shot <locale dir> <file name>
    mkdir -p "$OUT/$1"
    ad exec-out screencap -p > "$OUT/$1/$2.png"
    [ -s "$OUT/$1/$2.png" ] || die "empty screenshot $1/$2"
    log "  $1/$2.png"
}
tap_next() { sh_ input tap "$NEXT_X" "$NEXT_Y"; sleep 1.2; }

mkdir -p "$OUT"
rm -f "$OUT"/*/0[1-5]_*.png

# ---------- 01 onboarding: accessibility disclosure (step 2/5), one step state, five locales ----------
log "01 onboarding disclosure"
set_locale en
sh_ am start -W -n "$PKG/.MainActivity" >/dev/null
sleep 2
tap_next
wait_service
for loc in "${LOCALES[@]}"; do
    set_locale "${TAG[$loc]}"   # recreates the activity; rememberSaveable keeps step 2
    sleep 2.5
    shot "$loc" 01_onboarding_accessibility
done

# Finish onboarding in en: step 2 (service on) -> 3 (no step detector: Next) -> 4 (battery exempt: Next) -> 5 -> Home.
set_locale en
sleep 2
for _ in 1 2 3 4; do tap_next; done
sleep 1.5

# ---------- stats from real warning -> leave cycles ----------
warn_cycle() { # warn_cycle <stay seconds after the warning appears>
    sh_ am start -S -n "$TARGET" >/dev/null
    local up=0
    for _ in $(seq 1 30); do overlay_up && { up=1; break; }; sleep 0.2; done
    [ "$up" = 1 ] || die "no warning overlay on $TARGET (service unbound? sleep window?)"
    sleep "$1"
    sh_ input keyevent KEYCODE_BACK
    for _ in $(seq 1 30); do overlay_up || break; sleep 0.2; done
    sleep 1
}
log "stats: 4 warning -> leave cycles + 1 stay of 65 s (watch time; ends in the E6 hint, no step detector)"
wait_service
for _ in 1 2 3 4; do warn_cycle 0.7; done
warn_cycle 65

# ---------- 02 warning overlay over the fake short-form screen ----------
log "02 warning overlay"
for loc in "${LOCALES[@]}"; do
    set_locale "${TAG[$loc]}"
    sleep 1
    ok=0
    for attempt in 1 2 3; do
        wait_service
        sh_ am start -S -n "$TARGET" >/dev/null
        t0=0
        for _ in $(seq 1 30); do overlay_up && { t0=$(now_ms); break; }; sleep 0.1; done
        if [ "$t0" != 0 ]; then
            sleep 0.4   # first frame of the card
            shot "$loc" 02_warning_overlay
            # The 3 s countdown must still be running (else the card may already be the E6 hint).
            if [ $(( $(now_ms) - t0 )) -lt 2300 ] && overlay_up; then ok=1; fi
        fi
        sh_ input keyevent KEYCODE_BACK
        for _ in $(seq 1 30); do overlay_up || break; sleep 0.2; done
        sleep 1
        [ "$ok" = 1 ] && break
        log "  retry $loc overlay (attempt $attempt too slow or no overlay)"
    done
    [ "$ok" = 1 ] || die "could not capture the warning overlay for $loc"
done

# ---------- 03 Home ----------
log "03 Home"
set_locale en
sh_ am start -W -n "$PKG/.MainActivity" >/dev/null
sleep 2
for loc in "${LOCALES[@]}"; do
    set_locale "${TAG[$loc]}"
    sleep 2.5
    shot "$loc" 03_home
done

# ---------- navigation (no warning can be on screen from here on, so uiautomator dumps are safe) ----------
tap_text() { # tap_text <exact text>: scrolls Home down, finds the node, taps its center
    local xml bounds
    sh_ input swipe 540 1500 540 400 300
    sleep 1
    sh_ uiautomator dump /sdcard/sh_capture.xml >/dev/null
    xml=$(sh_ cat /sdcard/sh_capture.xml)
    sh_ rm -f /sdcard/sh_capture.xml
    bounds=$(printf '%s' "$xml" | grep -o "text=\"$1\"[^>]*bounds=\"\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]\"" \
        | head -1 | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]"/\1 \2 \3 \4/')
    [ -n "$bounds" ] || die "\"$1\" not found on screen"
    read -r x1 y1 x2 y2 <<< "$bounds"
    sh_ input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
    sleep 1.5
}

# ---------- 04 Stats ----------
log "04 Stats"
set_locale en
sleep 2
tap_text Stats
wait_service
for loc in "${LOCALES[@]}"; do
    set_locale "${TAG[$loc]}"
    sleep 2.5
    shot "$loc" 04_stats
done

# ---------- 05 Settings ----------
log "05 Settings"
set_locale en
sleep 2
sh_ input keyevent KEYCODE_BACK
sleep 1.5
tap_text Settings
wait_service
for loc in "${LOCALES[@]}"; do
    set_locale "${TAG[$loc]}"
    sleep 2.5
    shot "$loc" 05_settings
done

sh_ input keyevent KEYCODE_BACK
log "done: $OUT"
