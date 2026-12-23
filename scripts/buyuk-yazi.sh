#!/usr/bin/env bash
# Big-text check: for every theme, at the given system font scale, lists the home's texts that do not fit their
# box (SedirFit: cut at the bottom or side, or shortened with "…"). Sets font_scale on the device and puts it back.
# Needs a debug build. Usage: scripts/buyuk-yazi.sh [serial] [scale] [theme,theme]
set -u
SERIAL=${1:-emulator-5560}
SCALE=${2:-1.3}
ONLY=${3:-}
HERE=$(cd "$(dirname "$0")/.." && pwd)
export MSYS_NO_PATHCONV=1
A="adb -s $SERIAL"
OLD=$($A shell settings get system font_scale | tr -d '\r')
$A shell settings put system font_scale "$SCALE"
sleep 2
total=0; short=0
for t in $(ls "$HERE/home/src/main/assets/themes"); do
  if [ -n "$ONLY" ] && ! echo ",$ONLY," | grep -q ",$t,"; then continue; fi
  $A logcat -c
  $A shell am start -n app.sedir.home/.MainActivity --es themeid "$t" >/dev/null 2>&1
  for i in $(seq 1 20); do $A logcat -d -s SedirHome | grep -q "theme: $t shown" && break; sleep 1; done
  sleep 3
  $A logcat -c
  $A shell am start -n app.sedir.home/.MainActivity --ez textfit true >/dev/null 2>&1
  for i in $(seq 1 20); do $A logcat -d -s SedirFit | grep -q " done " && break; sleep 1; done
  done_line=$($A logcat -d -s SedirFit | grep " done " | sed 's/.*SedirFit: //')
  echo "$t: $done_line"
  $A logcat -d -s SedirFit | grep " fit " | sed 's/.*SedirFit: /   /'
  n=$(echo "$done_line" | sed -n 's/.* cut \([0-9]*\).*/\1/p'); total=$((total + ${n:-0}))
  m=$(echo "$done_line" | sed -n 's/.* short \([0-9]*\).*/\1/p'); short=$((short + ${m:-0}))
done
if [ "$OLD" = "null" ] || [ -z "$OLD" ]; then $A shell settings delete system font_scale >/dev/null; else $A shell settings put system font_scale "$OLD"; fi
echo "scale $SCALE total cut: $total, shortened: $short"
