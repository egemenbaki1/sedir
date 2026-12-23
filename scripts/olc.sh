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

# Gerçek Home tuşu (sanal kumanda, scripts/uinput/home.json): tuşun çekirdekteki anından
# Sedir'in ilk bitmiş karesine kadar geçen süre. İkisi de CLOCK_MONOTONIC; ms.
# Android 12+ HOME niyetini çalışan Sedir'e teslim eder ve am start süre vermez; bu ölçüm onu kapatır.
export MSYS_NO_PATHCONV=1
$A push scripts/uinput/home.json /data/local/tmp/home.json >/dev/null 2>&1
homekey() {
    $A shell dumpsys gfxinfo $PKG reset >/dev/null
    k=$($A shell "getevent -lt > /data/local/tmp/ge.txt 2>/dev/null & GP=\$!; sleep 0.5; uinput /data/local/tmp/home.json >/dev/null 2>&1; sleep 2; kill \$GP; grep -m1 'KEY_HOMEPAGE.*DOWN' /data/local/tmp/ge.txt" | sed 's/^\[ *//; s/\].*//')
    [ -n "$k" ] || { echo "?"; return; }
    case "$(front)" in "$PKG"/*) ;; *) echo "x"; return;; esac
    $A shell dumpsys gfxinfo $PKG framestats | awk -F, -v k="$k" '
        /---PROFILEDATA---/ { n++; next }
        n == 1 && $1 == "Flags" { for (i = 1; i <= NF; i++) { if ($i == "IntendedVsync") iv = i; if ($i == "FrameCompleted") fc = i }; next }
        n == 1 && iv && $iv / 1e9 > k { printf "%d", ($fc / 1e9 - k) * 1000; exit }'
}

{
echo "# Sedir ölçümü $TAG"
echo "cihaz: $($A shell getprop ro.product.model | tr -d '\r') · Android $($A shell getprop ro.build.version.release | tr -d '\r')"
echo "sürüm: $($A shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')"
echo

echo "## Home'a dönüş (sıcak, am start), ms: Ayarlar açılır, HOME niyeti; 5 kez. Android 12+'da 0 = süre verilmedi, alttaki ölçüme bakın"
W=""
for i in 1 2 3 4 5; do settings; W="$W $(home)"; sleep 2; done
echo "değerler:$W"
echo "$W" | tr ' ' '\n' | grep . | sort -n | awk '{a[NR]=$1} END {print "ortanca: " a[int((NR+1)/2)] " ms"}'
echo
echo "## Home tuşu → Sedir'in ilk karesi, ms: Ayarlar açılır, sanal kumandayla Home'a basılır; 5 kez"
echo "(x: Home Sedir'i açmadı; ?: tuş okunamadı)"
K=""
for i in 1 2 3 4 5; do settings; K="$K $(homekey)"; sleep 2; done
echo "değerler:$K"
echo "$K" | tr ' ' '\n' | grep -E '^[0-9]+$' | sort -n | awk '{a[NR]=$1} END {if (NR) print "ortanca: " a[int((NR+1)/2)] " ms"}'
echo

echo "## Home'dan hemen gezinme: Home, 0,7 sn, 12 ok tuşu 250 ms arayla (scripts/uinput/home-gez.json); 3 kez"
$A push scripts/uinput/home-gez.json /data/local/tmp/home-gez.json >/dev/null 2>&1
for i in 1 2 3; do
    settings; $A shell dumpsys gfxinfo $PKG reset >/dev/null
    $A shell "uinput /data/local/tmp/home-gez.json" >/dev/null 2>&1; sleep 0.5
    $A shell dumpsys gfxinfo $PKG | grep -E "Janky frames:|90th percentile|99th percentile" | sed 's/^ *//; s/ percentile//' | tr '\n' ' '; echo
    sleep 45
done
echo

echo "## Bellek, KB: PSS ve kirli (sistemin yazmadan geri alamadığı) bellek; önde ve 20 sn arka planda"
# Kirli = TOTAL satırının Private Dirty + SwapPss sütunları. Temiz sayfalar (APK, .so) baskıda bedavaya bırakılır;
# düşük bellekte Sedir'in öldürülüp soğuk açılması asıl kirli belleğe bağlı.
mem() { $A shell dumpsys meminfo $PKG | awk '$1 == "TOTAL" && $2 ~ /^[0-9]+$/ && NF >= 9 {printf "PSS %s · kirli %d · native %s", $2, $3 + $5, n; exit} $1 == "Native" && $2 == "Heap" && !n {n = $3}'; }
echo "önde: $(mem)"
settings; sleep 18
echo "arka planda: $(mem) · oom_adj $($A shell dumpsys activity processes $PKG | grep -m1 -o 'cur=[0-9]*')"
home >/dev/null; sleep 3
echo

echo "## Boştayken işlemci, Sedir önde, dokunulmuyor (%; 4 çekirdek = %400)"
echo "Sedir + YouTube penceresinin WebView süreci. Sessiz önizleme 40 sn oynar, sonra durur."
cpu() { $A shell top -b -d 2 -n "$1" 2>/dev/null | awk -v p="$PKG" '$NF == p || $NF ~ /sandboxed_process/ {s[n] += $9} /^Tasks:/ {n++} END {for (i = 1; i <= n; i++) if (i in s) printf "%s ", s[i]}'; }
echo "önizleme oynarken (ilk 12 sn): $(cpu 6)"
sleep 50
echo "dinlenirken (1 dk sonra): $(cpu 6)"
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
