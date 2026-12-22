#!/bin/sh
# Sedir ölçümü (docs/HEDEF.md çıtaları): sh scripts/olc.sh <cihaz> [etiket]
# Örnek: sh scripts/olc.sh 192.168.1.58:5555 beta18
# Sedir açıkça hedeflenir: Google TV'de genel HOME niyeti Google TV'yi açar.
# Yalnızca TV boşken çalıştırın: uygulama açar, Home'a basar ve kumanda tuşu gönderir.
# Bir şey oynuyorsa durur. Sonunda Sedir ana ekranı önde bırakılır.
set -u
DEV="${1:?cihaz gerekli, ör. 192.168.1.58:5555}"
TAG="${2:-$(date +%Y%m%d-%H%M)}"
PKG=app.sedir.home
A="adb -s $DEV"
OUT="docs/olcum/$TAG.txt"
mkdir -p docs/olcum

front() { $A shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | sed 's/.*u0 //; s/ .*//'; }
playing() { $A shell dumpsys media_session | grep -c 'state=PlaybackState {state=3'; }

if [ "$(playing)" != "0" ]; then echo "Bir şey oynuyor; ölçüm yapılmadı."; exit 1; fi
case "$(front)" in "$PKG"/*) ;; *) echo "Önde Sedir yok ($(front)); ölçüm yapılmadı."; exit 1;; esac

home() { $A shell am start -W -n $PKG/.MainActivity -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | grep -m1 TotalTime | tr -dc 0-9; }
settings() { $A shell am start -W -a android.settings.SETTINGS >/dev/null 2>&1; sleep 2; }

{
echo "# Sedir ölçümü $TAG"
echo "cihaz: $($A shell getprop ro.product.model | tr -d '\r') · Android $($A shell getprop ro.build.version.release | tr -d '\r')"
echo "sürüm: $($A shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')"
echo

echo "## Home'a dönüş (sıcak), ms: Ayarlar açılır, Home'a basılır; 5 kez"
W=""
for i in 1 2 3 4 5; do settings; W="$W $(home)"; sleep 2; done
echo "değerler:$W"
echo "$W" | tr ' ' '\n' | grep . | sort -n | awk '{a[NR]=$1} END {print "ortanca: " a[int((NR+1)/2)] " ms"}'
echo

echo "## Bellek (PSS)"
$A shell dumpsys meminfo $PKG | grep -m1 -i "TOTAL PSS\|TOTAL:" | tr -s ' '
echo

echo "## Boştayken işlemci: 6 × 2 sn, Sedir önde, dokunulmuyor"
PID=$($A shell pidof $PKG | tr -d '\r')
$A shell top -b -d 2 -n 6 -p "$PID" 2>/dev/null | grep " $PKG" | awk '{print $9}' | tr '\n' ' ' | sed 's/^/%CPU: /'
echo
echo

echo "## Kaydırma: 40 kumanda tuşu (sağ ×20, sol ×20), kare istatistiği"
$A shell dumpsys gfxinfo $PKG reset >/dev/null
for i in $(seq 1 20); do $A shell input keyevent 22; done
for i in $(seq 1 20); do $A shell input keyevent 21; done
sleep 1
$A shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" | sed 's/^ *//' | head -6
echo

echo "## Soğuk açılış, ms: süreç kapatılır, Home'a basılır; 3 kez"
C=""
for i in 1 2 3; do $A shell am force-stop $PKG; sleep 2; C="$C $(home)"; sleep 4; done
echo "değerler:$C"
} | tee "$OUT"

$A shell am start -n $PKG/.MainActivity -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1
echo "→ $OUT"
