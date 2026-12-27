#!/usr/bin/env bash
# Focus clipping check: for every theme, focuses each focusable on the home in turn and lists the ones whose
# focused look (scale plus an 18 px glow margin) reaches past a box that clips it, or past the screen.
# Needs a debug build in front (themeid and clipcheck are debug-only extras). Usage: scripts/kirpma.sh [serial] [theme,theme]
set -u
SERIAL=${1:-emulator-5560}
ONLY=${2:-}
HERE=$(cd "$(dirname "$0")/.." && pwd)
export MSYS_NO_PATHCONV=1
A="adb -s $SERIAL"
total=0
for t in $(ls "$HERE/home/src/main/assets/themes"); do
  if [ -n "$ONLY" ] && ! echo ",$ONLY," | grep -q ",$t,"; then continue; fi
  $A logcat -c
  $A shell am start -n app.sedir.home/.MainActivity --es themeid "$t" >/dev/null 2>&1
  for i in $(seq 1 20); do $A logcat -d -s SedirHome | grep -q "theme: $t shown" && break; sleep 1; done
  sleep 2
  $A logcat -c
  $A shell am start -n app.sedir.home/.MainActivity --ez clipcheck true >/dev/null 2>&1
  for i in $(seq 1 60); do $A logcat -d -s SedirClip | grep -q " done " && break; sleep 1; done
  done_line=$($A logcat -d -s SedirClip | grep " done " | sed 's/.*SedirClip: //')
  echo "$t: $done_line"
  $A logcat -d -s SedirClip | grep " clip " | sed 's/.*SedirClip: /   /'
  n=$(echo "$done_line" | sed -n 's/.*cut \([0-9]*\).*/\1/p'); total=$((total + ${n:-0}))
done
echo "total cut: $total"
