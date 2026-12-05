#!/usr/bin/env sh
# Installs Sedir Launcher on an Android TV over the network.
# Usage: ./install.sh <tv-ip> [folder-with-apks]
# On the TV: Settings › Device Preferences › About › press "Build" 7 times,
# then Developer options › turn on USB debugging (network debugging on some boxes).
set -e
TV="${1:?usage: install.sh <tv-ip> [apk-folder]}"
DIR="${2:-.}"
command -v adb >/dev/null || { echo "adb not found: install Android platform-tools"; exit 1; }
adb connect "$TV:5555"
echo "If the TV asks 'Allow USB debugging?', choose Always allow, then press Enter."
read -r _
for apk in Sedir-Launcher.apk; do
  echo "Installing $apk…"
  adb -s "$TV:5555" install -r "$DIR/$apk"
done
adb -s "$TV:5555" shell cmd package set-home-activity app.sedir.home/.MainActivity || true
echo "Done. Press Home on the remote; Sedir is the home screen."
