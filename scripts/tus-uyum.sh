#!/usr/bin/env bash
# Key compatibility (ACIKLAR #7): with Sedir's Home helper on, every other remote key must behave as on the stock TV.
#   scripts/tus-uyum.sh <adb-serial> [--enable-helper]
# Presses real keys through a virtual remote (uinput) and checks what the TV did. --enable-helper switches the helper
# on first and is refused on anything but an emulator (a person's accessibility settings are theirs).
set -uo pipefail
SERIAL=${1:?adb serial}; ADB="adb -s $SERIAL"; export MSYS_NO_PATHCONV=1
if [ "${2:-}" = "--enable-helper" ]; then
  case "$SERIAL" in emulator-*) ;; *) echo "--enable-helper: emulator only" >&2; exit 2;; esac
  $ADB shell settings put secure enabled_accessibility_services app.sedir.home/app.sedir.home.HomeKey
  $ADB shell settings put secure accessibility_enabled 1; sleep 3
fi
helper=$($ADB shell settings get secure enabled_accessibility_services | tr -d '\r' | grep -c HomeKey)
press() {   # $1 = Linux key code; one press through a virtual remote
  local f=/data/local/tmp/sedir-key-$1.json
  $ADB shell "printf '%s\n' '{\"id\":1,\"command\":\"register\",\"name\":\"Sedir Key Test\",\"vid\":4660,\"pid\":22137,\"bus\":\"usb\",\"configuration\":[{\"type\":100,\"data\":[1]},{\"type\":101,\"data\":[$1]}]}' '{\"id\":1,\"command\":\"delay\",\"duration\":1200}' '{\"id\":1,\"command\":\"inject\",\"events\":[1,$1,1,0,0,0,1,$1,0,0,0,0]}' '{\"id\":1,\"command\":\"delay\",\"duration\":600}' > $f; uinput - < $f >/dev/null 2>&1"
  sleep 1
}
vol() { $ADB shell cmd media_session volume --stream 3 --get 2>/dev/null | grep -o 'volume is [0-9]*' | grep -o '[0-9]*$'; }
muted() { $ADB shell dumpsys audio | grep -m1 -E "STREAM_MUSIC|- STREAM_MUSIC" -A3 | grep -m1 -o 'Muted: [a-z]*' | cut -d' ' -f2; }
top() { $ADB shell dumpsys activity activities | grep -m1 topResumedActivity | grep -o '[a-z][a-zA-Z0-9_.]*/[.a-zA-Z0-9_$]*' | head -1; }
row() { printf '%-22s %-8s %s\n' "$1" "$2" "$3"; }
echo "helper: $([ "$helper" -gt 0 ] && echo on || echo off) · $($ADB shell getprop ro.build.fingerprint | tr -d '\r')"
pass=0; fail=0
ok() { if [ "$2" = PASS ]; then pass=$((pass+1)); else fail=$((fail+1)); fi; row "$1" "$2" "$3"; }
$ADB shell am start -n app.sedir.home/.MainActivity >/dev/null 2>&1; sleep 3
v0=$(vol); press 114; v1=$(vol); press 115; v2=$(vol)
[ -n "$v0" ] && [ "${v1:-x}" -lt "$v0" ] 2>/dev/null && ok "Volume down" PASS "$v0 → $v1" || ok "Volume down" FAIL "$v0 → $v1"
[ -n "$v1" ] && [ "${v2:-x}" -gt "$v1" ] 2>/dev/null && ok "Volume up" PASS "$v1 → $v2" || ok "Volume up" FAIL "$v1 → $v2"
m0=$(muted); press 113; m1=$(muted); press 113; m2=$(muted)
[ "$m0" != "$m1" ] && [ "$m0" = "$m2" ] && ok "Mute" PASS "$m0 → $m1 → $m2" || ok "Mute" FAIL "$m0 → $m1 → $m2"
$ADB shell am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 3; a=$(top); press 158; sleep 1; b=$(top)
[ "$a" != "$b" ] && ok "Back" PASS "${a%%/*} → ${b%%/*}" || ok "Back" FAIL "$a → $b"
$ADB shell am start -n app.sedir.home/.MainActivity >/dev/null 2>&1; sleep 2
# Play/Pause on a real video: Zapla plays $ZAPLA_URL (needs $ZAPLA_TOKEN and adb forward 8686); skipped otherwise.
if [ -n "${ZAPLA_TOKEN:-}" ] && [ -n "${ZAPLA_URL:-}" ]; then
  H="X-Zapla-Token: $ZAPLA_TOKEN"; $ADB forward tcp:8686 tcp:8686 >/dev/null
  zst() { curl -s -H "$H" http://127.0.0.1:8686/status | grep -o '"playing":[a-z]*' | cut -d: -f2; }
  $ADB shell am start -n com.zapla.tv/.ReadyActivity >/dev/null 2>&1; sleep 4
  curl -s -o /dev/null -H "$H" -H "Content-Type: application/json" -d "{\"url\":\"$ZAPLA_URL\",\"title\":\"Tus testi\"}" http://127.0.0.1:8686/play; sleep 8
  p0=$(zst); press 164; p1=$(zst); press 164; p2=$(zst)
  [ "$p0" = true ] && [ "$p1" = false ] && [ "$p2" = true ] && ok "Play/Pause" PASS "$p0 → $p1 → $p2" || ok "Play/Pause" FAIL "$p0 → $p1 → $p2"
  curl -s -o /dev/null -H "$H" -H "Content-Type: application/json" -d '{"action":"stop"}' http://127.0.0.1:8686/control
  $ADB shell am start -n app.sedir.home/.MainActivity >/dev/null 2>&1
else row "Play/Pause" "SKIP" "set ZAPLA_TOKEN and ZAPLA_URL to test on a video"; fi
echo "$(date '+%F %T')  pass=$pass fail=$fail"
[ "$fail" -eq 0 ]
