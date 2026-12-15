#!/bin/sh
# Theme QA before every release: opens each built-in theme on a real TV, takes a screenshot of the home screen
# and of the control centre, and fails if Sedir crashed. Sends no key presses; the user's theme is put back.
#
#   sh scripts/qa-themes.sh <tv-ip[:port]> [out-dir]
#
# Run it only while the Sedir home screen is in front (the script checks and stops otherwise).
set -u
TV="${1:?usage: qa-themes.sh <tv-ip[:port]> [out-dir]}"
case "$TV" in *:*) ;; *) TV="$TV:5555" ;; esac
OUT="${2:-build/qa/$(date +%Y%m%d-%H%M)}"
PKG=app.sedir.home
HERE=$(cd "$(dirname "$0")/.." && pwd)
THEMES=$(ls "$HERE/home/src/main/assets/themes")

adb connect "$TV" >/dev/null 2>&1
front() { adb -s "$TV" shell 'dumpsys activity activities | grep mResumedActivity' 2>/dev/null; }
case "$(front)" in *"$PKG"*) ;; *) echo "Sedir is not in front on $TV; try again from the home screen."; exit 2 ;; esac

# the theme in use: Sedir logs it at start ("theme: <id> wall: <n>")
if ! adb -s "$TV" shell dumpsys package "$PKG" | grep -q 'flags=.*DEBUGGABLE'; then
  echo "Requires a debug build. Use Settings > Theme on signed releases."
  exit 2
fi
ORIG=$(adb -s "$TV" logcat -d -s SedirHome:I 2>/dev/null | grep -o 'theme: [a-z0-9-]*' | tail -1 | cut -d' ' -f2)
mkdir -p "$OUT"
adb -s "$TV" logcat -c
fail=0
for t in $THEMES; do
  adb -s "$TV" shell am start -n $PKG/.MainActivity --es themeid "$t" >/dev/null
  sleep 6
  case "$(front)" in *"$PKG"*) ;; *) echo "stopped: something else came to the front"; fail=1; break ;; esac
  adb -s "$TV" exec-out screencap -p > "$OUT/$t.png"
  adb -s "$TV" shell am start -n $PKG/.MainActivity --ez controlcenter true >/dev/null
  sleep 2
  adb -s "$TV" exec-out screencap -p > "$OUT/$t-control.png"
  adb -s "$TV" shell am start -n $PKG/.MainActivity --ez controlcenter false >/dev/null
  sleep 1
  echo "ok  $t"
done
[ -n "$ORIG" ] && adb -s "$TV" shell am start -n $PKG/.MainActivity --es themeid "$ORIG" >/dev/null && echo "theme restored: $ORIG"

if adb -s "$TV" logcat -d -b crash 2>/dev/null | grep -q "$PKG"; then
  echo "CRASH:"; adb -s "$TV" logcat -d -b crash | grep -A12 "$PKG" | head -40; fail=1
fi
echo "screenshots: $OUT"
exit $fail
