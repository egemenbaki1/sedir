"""Screen-reader names on every theme's home screen (debug build on a device or emulator).

    python scripts/adlar.py <adb-serial> [out-file] [theme,theme…]

For each theme: switch to it (debug `themeid`), then the debug `namecheck` extra lists every item the one-key scan
and a screen reader visit, with the name they would say (Access.label). An item with no name is read as just
"button", or skipped. Writes a TSV of all items and prints the unnamed ones per theme.
"""
import os
import subprocess
import sys
import time

SERIAL = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.join("build", "adlar.tsv")
PKG = "app.sedir.home"
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
THEMES = sorted(os.listdir(os.path.join(HERE, "home", "src", "main", "assets", "themes")))
if len(sys.argv) > 3 and sys.argv[3]: THEMES = [t for t in THEMES if t in sys.argv[3].split(",")]
ENV = dict(os.environ, MSYS_NO_PATHCONV="1")
sys.stdout.reconfigure(encoding="utf-8")


def adb(*a):
    return subprocess.run(["adb", "-s", SERIAL, *a], capture_output=True, env=ENV).stdout.decode("utf-8", "replace")


def start(*extra):
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", *extra)


rows, total, unnamed_total = [], 0, 0
os.makedirs(os.path.dirname(OUT) or ".", exist_ok=True)
for theme in THEMES:
    start("--es", "themeid", theme)
    time.sleep(9)
    adb("logcat", "-c")
    start("--ez", "namecheck", "true")
    lines = []
    for _ in range(20):
        time.sleep(1)
        lines = [l.split("SedirName: ", 1)[1] for l in adb("logcat", "-d", "-s", "SedirName:I").splitlines() if "SedirName: " in l]
        if any(l.startswith("SUM ") for l in lines): break
    items = [l for l in lines if not l.startswith("SUM ")]
    bad = [l for l in items if l.startswith("ADSIZ ")]
    total += len(items)
    unnamed_total += len(bad)
    print("%-14s items %3d  unnamed %d" % (theme, len(items), len(bad)))
    for b in bad: print("    " + b)
    for l in items: rows.append(theme + "\t" + l)
with open(OUT, "w", encoding="utf-8") as f:
    f.write("theme\titem\n" + "\n".join(rows) + "\n")
print("themes %d, items %d, unnamed %d -> %s" % (len(THEMES), total, unnamed_total, OUT))
