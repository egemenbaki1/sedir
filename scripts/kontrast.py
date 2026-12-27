#!/usr/bin/env python3
"""Text contrast audit for every built-in theme (ACIKLAR #15).

    python scripts/kontrast.py <adb-serial> [out-dir] [theme,theme…] [sky]

sky (optional): dawn, day, dusk or night, sent as the debug-only `skymode` extra, for themes whose sky follows the hour.

Needs a debug build in front, with no panel open (themes are switched with the debug-only `themeid` extra; the theme in use is put back).
For each theme it takes a screenshot and the text Sedir lists (debug `dumptext`: TextViews, plus the words scenes paint
themselves, caught by TextProbe), then estimates each text's contrast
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
if len(sys.argv) > 3 and sys.argv[3]: THEMES = [t for t in THEMES if t in sys.argv[3].split(",")]
SKY = sys.argv[4] if len(sys.argv) > 4 else None
ENV = dict(os.environ, MSYS_NO_PATHCONV="1")

def adb(*a, binary=False):
    r = subprocess.run(["adb", "-s", SERIAL, *a], capture_output=True, env=ENV)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")

def lum(p):
    def ch(v):
        v /= 255.0
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    return 0.2126 * ch(p[0]) + 0.7152 * ch(p[1]) + 0.0722 * ch(p[2])

def ratio(px, edge=2.0):
    """Contrast of one patch: its median is the background, the pixels farthest from it (the edge-th percentile from
    either end) the ink. Narrow strips use a smaller edge: widely spaced capitals leave only a few ink pixels in one."""
    px = sorted(px)
    bg = px[len(px) // 2]
    k = int(len(px) * edge / 100)
    lo, hi = px[max(0, k)], px[min(len(px) - 1, len(px) - 1 - k)]
    fg = lo if abs(bg - lo) > abs(hi - bg) else hi
    a, b = max(fg, bg), min(fg, bg)
    return (a + 0.05) / (b + 0.05)

def contrast(img, box, color=None):
    """Worst readable strip of the text box, at full resolution.

    The box is cut into vertical strips about one letter-pair wide; each strip gets its own background (its median).
    A sun, a halo or a gradient behind part of the line is then that strip's background instead of being taken for
    letters, which a single median over the whole box got wrong. Strips without ink (gaps, ratio < 1.15) are skipped;
    the result is the lowest ratio among the strips that hold letters.

    A strip of letters drawn on an equally bright patch (white text over the sun) looks exactly like a gap, so the
    share of blank strips comes back too: the caller lists a box with many of them for a look."""
    x0, y0, x1, y1 = box
    if x1 - x0 < 4 or y1 - y0 < 4: return None, 0.0
    crop = img.crop(box).convert("RGB")
    w, h = crop.size
    data = crop.get_flattened_data() if hasattr(Image.Image, "get_flattened_data") else list(crop.getdata())
    lums = [lum(p) for p in data]
    step = max(12, int(h * 0.9))   # about two letters
    # The ink is one colour for the whole line: taken once, from the pixels farthest from the line's median. A strip
    # holding only the anti-aliased fringe of a thin letter would otherwise take that fringe for the ink (1.2:1 for
    # light grey text that is really 8:1 on black).
    srt = sorted(lums)
    med = srt[len(srt) // 2]
    k = max(0, int(len(srt) * 0.004))
    lo, hi = srt[k], srt[len(srt) - 1 - k]
    ink = lo if abs(med - lo) > abs(hi - med) else hi
    rgb = None
    if color is not None:   # the colour Sedir says it draws in (#AARRGGBB): blended over each strip's background
        ca, cr, cg, cb = (color >> 24) & 255, (color >> 16) & 255, (color >> 8) & 255, color & 255
        rgb = (ca / 255.0, (cr, cg, cb))
    worst, strips, blank = None, 0, 0
    for sx in range(0, w, step):
        ex = min(w, sx + step)
        if ex - sx < 6: continue
        strips += 1
        strip = [lums[y * w + x] for y in range(h) for x in range(sx, ex)]
        bg = sorted(strip)[len(strip) // 2]
        near = sum(1 for v in strip if abs(v - bg) > 0.6 * abs(ink - bg))
        r = (max(ink, bg) + 0.05) / (min(ink, bg) + 0.05)
        if near < 3 or r < 1.15: blank += 1; continue
        if rgb is not None:   # the known colour, not the pixel guess: a sun or halo in the box is not taken for the letters
            order = sorted(range(len(strip)), key=lambda i: strip[i])
            mi = order[len(order) // 2]
            bx, by = sx + mi % (ex - sx), mi // (ex - sx)
            bgc = data[by * w + bx][:3]
            al, c3 = rgb
            eff = tuple(al * c3[i] + (1 - al) * bgc[i] for i in range(3))
            r = (max(lum(eff), bg) + 0.05) / (min(lum(eff), bg) + 0.05)   # no letters in this strip (or letters as bright as what is behind them)
        worst = r if worst is None else min(worst, r)
    return (worst if worst is not None else ratio(lums)), blank / max(1, strips)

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
rows, worst, checks = [], {}, []
for t in THEMES:
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", t)   # the theme switch returns before other extras are read
    for _ in range(30):   # wait until Sedir says it drew this theme: a screenshot of the previous one would be measured against this one's text
        if re.search(r"theme: " + re.escape(t) + r"\b", adb("logcat", "-d", "-s", "SedirHome:I")): break
        time.sleep(1)
    else:
        print("skip", t, "(theme did not load)"); continue
    if SKY:   # its own intent, after the theme is drawn
        adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "skymode", SKY)
        time.sleep(2)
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
        for m in re.finditer(r"SedirText: (-?\d+),(-?\d+),(-?\d+),(-?\d+)\|(.*?)(?:\|#([0-9A-F]{8}))?\s*$", log, re.M):
            out.append((tuple(int(m.group(i)) for i in range(1, 5)), m.group(5).strip(), int(m.group(6), 16) if m.group(6) else None))
        return out
    found = texts()
    if found is None: print("skip", t, "(no text list)"); continue
    img = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True)))   # right after the list: the same frame
    scale = 1080.0 / img.height
    n = bad = 0
    for box, text, color in found:
        box = (max(0, box[0]), max(0, box[1]), min(img.width, box[2]), min(img.height, box[3]))
        c, blankfrac = contrast(img, box, color)
        if c is None or c < 1.15: continue   # nothing drawn there: a hidden view (alpha 0), not a faint one
        large = (box[3] - box[1]) * scale >= 40
        need = 3.0 if large else 4.5
        n += 1
        if c < need:
            bad += 1
            rows.append((t, round(c, 2), need, text[:40].replace("\n", " "), box))
        elif blankfrac >= 0.25 and len(text.strip()) > 3:   # part of the line may be invisible (or widely spaced): look
            checks.append((t, round(c, 2), "check %d%% blank" % round(100 * blankfrac), text[:40].replace("\n", " "), box))
    worst[t] = (n, bad)
    img.save(os.path.join(OUT, t + ("-" + SKY if SKY else "") + ".png"))
    print("%-14s texts %3d  below %d" % (t, n, bad))
if orig: adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", orig)
with open(os.path.join(OUT, "kontrast.tsv"), "w", encoding="utf-8") as f:
    f.write("theme\tratio\tneeds\ttext\tbounds\n")
    for r in rows + checks: f.write("\t".join(str(v) for v in r) + "\n")
total = sum(v[0] for v in worst.values()); low = sum(v[1] for v in worst.values())
print("texts %d, below threshold %d (%.1f%%), to look at %d -> %s" % (total, low, 100.0 * low / max(1, total), len(checks), os.path.join(OUT, "kontrast.tsv")))
