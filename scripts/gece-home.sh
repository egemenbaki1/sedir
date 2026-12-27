#!/usr/bin/env bash
# Nightly Home-key check (ACIKLAR #16): after a Google TV or Android TV update, does the remote's Home key still open Sedir?
#   scripts/gece-home.sh <adb-serial> [--enable-helper]
# Presses a real Home key (uinput, as a remote does) from several places and checks that Sedir is in front.
# --enable-helper switches on Sedir's Home key helper first; it is refused on anything but an emulator, because
# accessibility settings on a person's TV are theirs to change.
set -uo pipefail
SERIAL=${1:?adb serial}; ADB="adb -s $SERIAL"
HERE=$(cd "$(dirname "$0")" && pwd)
if [ "${2:-}" = "--enable-helper" ]; then
  case "$SERIAL" in emulator-*) ;; *) echo "--enable-helper: emulator only" >&2; exit 2;; esac
  MSYS_NO_PATHCONV=1 $ADB shell settings put secure enabled_accessibility_services app.sedir.home/app.sedir.home.HomeKey
  MSYS_NO_PATHCONV=1 $ADB shell settings put secure accessibility_enabled 1
  sleep 3
fi
SRC="$HERE/uinput/home.json"; command -v cygpath >/dev/null && SRC=$(cygpath -w "$SRC")   # Windows adb needs C:\ paths
MSYS_NO_PATHCONV=1 $ADB push "$SRC" /data/local/tmp/sedir-home.json >/dev/null || { echo "push failed" >&2; exit 2; }
top() { $ADB shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | grep -o '[a-z][a-zA-Z0-9_.]*/[.a-zA-Z0-9_$]*' | head -1; }
home() { MSYS_NO_PATHCONV=1 $ADB shell "uinput - < /data/local/tmp/sedir-home.json" >/dev/null 2>&1; sleep 2.5; }
pass=0; fail=0
check() {   # $1 = where we start, $2 = command that brings it to the front
  eval "$2" >/dev/null 2>&1; sleep 4
  local from; from=$(top); home; local now; now=$(top)
  if [[ "$now" == app.sedir.home/* ]]; then pass=$((pass+1)); echo "PASS  $1 ($from) -> $now"
  else fail=$((fail+1)); echo "FAIL  $1 ($from) -> $now"; fi
}
check "Sedir"          "MSYS_NO_PATHCONV=1 $ADB shell am start -n app.sedir.home/.MainActivity"
check "System settings" "MSYS_NO_PATHCONV=1 $ADB shell am start -a android.settings.SETTINGS"
# the stock home: Google TV's launcherx or Android TV's tvlauncher (Mi Box), whichever this TV has
STOCK=""; for p in com.google.android.apps.tv.launcherx com.google.android.tvlauncher; do $ADB shell pm path "$p" >/dev/null 2>&1 && { STOCK=$p; break; }; done
[ -n "$STOCK" ] && check "Stock home"     "MSYS_NO_PATHCONV=1 $ADB shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -p $STOCK"
check "Play Store"     "MSYS_NO_PATHCONV=1 $ADB shell monkey -p com.android.vending -c android.intent.category.LEANBACK_LAUNCHER 1"
if $ADB shell pm path com.zapla.tv >/dev/null 2>&1; then check "Zapla" "MSYS_NO_PATHCONV=1 $ADB shell am start -n com.zapla.tv/.ReadyActivity"; fi
echo "$(date '+%F %T')  $($ADB shell getprop ro.build.fingerprint | tr -d '\r')  pass=$pass fail=$fail"
[ "$fail" -eq 0 ]
