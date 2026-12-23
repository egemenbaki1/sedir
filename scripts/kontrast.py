#!/usr/bin/env python3
"""Text contrast audit for every built-in theme (ACIKLAR #15).

    python scripts/kontrast.py <adb-serial> [out-dir] [theme,theme…]

Needs a debug build in front, with no panel open (themes are switched with the debug-only `themeid` extra; the theme in use is put back).
For each theme it takes a screenshot and the window's text nodes (uiautomator), then estimates each text's contrast
against what is behind it: the median of the box is the background, the pixels farthest from it are the letters.
WCAG thresholds: 4.5:1, or 3:1 for large text (box at least 40 px tall on a 1080p screen). Wallpapers vary, so this is
an estimate: a failing line is worth a look, a passing one is not proof.
"""
import io, os, re, subprocess, sys, time, xml.etree.ElementTree as ET
from PIL import Image

SERIAL = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.join("build", "kontrast", time.strftime("%Y%m%d-%H%M"))
PKG = "app.sedir.home"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
THEMES = sorted(os.listdir(os.path.join(HERE, "home", "src", "main", "assets", "themes")))
if len(sys.argv) > 3: THEMES = [t for t in THEMES if t in sys.argv[3].split(",")]
ENV = dict(os.environ, MSYS_NO_PATHCONV="1")

def adb(*a, binary=False):
    r = subprocess.run(["adb", "-s", SERIAL, *a], capture_output=True, env=ENV)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")

def lum(p):
    def ch(v):
        v /= 255.0
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    return 0.2126 * ch(p[0]) + 0.7152 * ch(p[1]) + 0.0722 * ch(p[2])

def contrast(img, box):
    x0, y0, x1, y1 = box
    if x1 - x0 < 4 or y1 - y0 < 4: return None
    px = [lum(p) for p in img.crop(box).convert("RGB").resize((min(160, x1 - x0), min(40, y1 - y0))).get_flattened_data()] if hasattr(Image.Image, "get_flattened_data") else [lum(p) for p in img.crop(box).convert("RGB").resize((min(160, x1 - x0), min(40, y1 - y0))).getdata()]
    px.sort()
    bg = px[len(px) // 2]
    lo, hi = px[max(0, len(px) * 2 // 100)], px[min(len(px) - 1, len(px) * 98 // 100)]
    fg = lo if abs(bg - lo) > abs(hi - bg) else hi
    a, b = max(fg, bg), min(fg, bg)
    return (a + 0.05) / (b + 0.05)

def front():
    return PKG in adb("shell", "dumpsys activity activities | grep -m1 ResumedActivity")

if PKG not in adb("shell", "dumpsys", "package", PKG) or "DEBUGGABLE" not in adb("shell", "dumpsys package " + PKG + " | grep flags="):
    sys.exit("needs a debug build of Sedir")
for _ in range(10):   # right after "am start" the stock home can still be reported in front for a moment
    if front(): break
    time.sleep(1)
else: sys.exit("Sedir is not in front; start from its home screen")
orig = (re.findall(r"theme: ([a-z0-9-]+)", adb("logcat", "-d", "-s", "SedirHome:I")) or [None])[-1]
os.makedirs(OUT, exist_ok=True)
rows, worst = [], {}
for t in THEMES:
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", t)
    for _ in range(30):   # wait until Sedir says it drew this theme: a screenshot of the previous one would be measured against this one's text
        if re.search(r"theme: " + re.escape(t) + r"\b", adb("logcat", "-d", "-s", "SedirHome:I")): break
        time.sleep(1)
    else:
        print("skip", t, "(theme did not load)"); continue
    time.sleep(2)   # entrance animations
    for _ in range(2): adb("shell", "input", "keyevent", "BACK"); time.sleep(0.6)   # an open panel would cover the home
    time.sleep(1.5)
    if not front(): print("stopped: something else came to the front"); break
    def texts():
        adb("logcat", "-c")
        adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--ez", "dumptext", "true")
        for _ in range(20):   # Sedir logs what the viewer sees (tag SedirText), ending with "end"
            log = adb("logcat", "-d", "-s", "SedirText:I")
            if re.search(r"SedirText: end", log): break
            time.sleep(0.5)
        else: return None
        out = []
        for m in re.finditer(r"SedirText: (-?\d+),(-?\d+),(-?\d+),(-?\d+)\|(.*)", log):
            out.append((tuple(int(m.group(i)) for i in range(1, 5)), m.group(5).strip()))
        return out
    found = texts()
    if found is None: print("skip", t, "(no text list)"); continue
    img = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True)))   # right after the list: the same frame
    scale = 1080.0 / img.height
    n = bad = 0
    for box, text in found:
        box = (max(0, box[0]), max(0, box[1]), min(img.width, box[2]), min(img.height, box[3]))
        c = contrast(img, box)
        if c is None or c < 1.15: continue   # nothing drawn there: a hidden view (alpha 0), not a faint one
        large = (box[3] - box[1]) * scale >= 40
        need = 3.0 if large else 4.5
        n += 1
        if c < need:
            bad += 1
            rows.append((t, round(c, 2), need, text[:40].replace("\n", " "), box))
    worst[t] = (n, bad)
    img.save(os.path.join(OUT, t + ".png"))
    print("%-14s texts %3d  below %d" % (t, n, bad))
if orig: adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", orig)
with open(os.path.join(OUT, "kontrast.tsv"), "w", encoding="utf-8") as f:
    f.write("theme\tratio\tneeds\ttext\tbounds\n")
    for r in rows: f.write("\t".join(str(v) for v in r) + "\n")
total = sum(v[0] for v in worst.values()); low = sum(v[1] for v in worst.values())
print("texts %d, below threshold %d (%.1f%%) -> %s" % (total, low, 100.0 * low / max(1, total), os.path.join(OUT, "kontrast.tsv")))
