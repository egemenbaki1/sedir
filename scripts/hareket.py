"""Motion audit for every built-in theme (ACIKLAR #15, "Still screen").

    python scripts/hareket.py <adb-serial> [out.tsv] [theme,theme...]

Needs a debug build of Sedir in front with no panel open (themes are switched with the debug-only `themeid` extra; the
theme in use is put back). For each theme it waits until the theme is drawn, takes two screenshots 2 s apart and
reports how much of the screen changed: the share of pixels whose colour moved by more than 24 in any channel, and the
bounding box of the changes. Run it once with "Still screen" off and once on, and compare.
"""
import io, os, re, subprocess, sys, time
from PIL import Image, ImageChops

SERIAL = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else "hareket.tsv"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
THEMES = sys.argv[3].split(",") if len(sys.argv) > 3 else sorted(os.listdir(os.path.join(HERE, "home", "src", "main", "assets", "themes")))
PKG = "app.sedir.home"

def adb(*a, binary=False):
    r = subprocess.run(["adb", "-s", SERIAL] + list(a), capture_output=True, timeout=120)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")

def shot():
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")

def changed(a, b):
    d = ImageChops.difference(a, b).convert("L").point(lambda v: 255 if v > 24 else 0)
    hist = d.histogram()
    return hist[255] / float(a.size[0] * a.size[1]), d.getbbox()

orig = (re.findall(r"theme: ([a-z0-9-]+)", adb("logcat", "-d", "-s", "SedirHome:I")) or [None])[-1]
rows = []
for t in THEMES:
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", t)
    for _ in range(30):
        if re.search(r"theme: " + re.escape(t) + r"\b", adb("logcat", "-d", "-s", "SedirHome:I")): break
        time.sleep(1)
    else:
        print("skip", t); continue
    time.sleep(4)   # entry animations settle
    a = shot(); time.sleep(2); b = shot()
    frac, box = changed(a, b)
    rows.append((t, frac, box))
    print("%-14s %6.2f%%  %s" % (t, frac * 100, box), flush=True)
if orig: adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", orig)
with open(OUT, "w", encoding="utf-8") as f:
    f.write("theme\tchanged_pct\tbbox\n")
    for t, frac, box in rows: f.write("%s\t%.3f\t%s\n" % (t, frac * 100, box))
