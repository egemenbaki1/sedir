"""CPU load of the home with and without the YouTube mini screen (ACIKLAR #3, "load while the preview plays").

    python scripts/onizleme-yuk.py <adb-serial> [theme,theme…] [seconds]

Needs a debug build in front. For each theme (debug `themeid` extra) it measures Sedir's own process for N seconds
(default 20) twice: mini screen on, then off (debug `tubeshow` extra, the same preference as its Settings row), and
prints the share of one core used, from /proc/<pid>/stat (utime + stime) over the wall time. The mini screen's video is
decoded by the WebView's renderer process; its load is measured separately (the sandboxed renderer's /proc stat).
The preference is put back on at the end.
"""
import os, re, subprocess, sys, time

SERIAL = sys.argv[1]
THEMES = sys.argv[2].split(",") if len(sys.argv) > 2 and sys.argv[2] else ["lazer", "moduler", "disko", "caz", "kolay"]
SECS = float(sys.argv[3]) if len(sys.argv) > 3 else 20.0
PKG = "app.sedir.home"
ENV = dict(os.environ, MSYS_NO_PATHCONV="1")
sys.stdout.reconfigure(encoding="utf-8", errors="replace")

def adb(*a):
    return subprocess.run(["adb", "-s", SERIAL, *a], capture_output=True, env=ENV).stdout.decode("utf-8", "replace")

HZ = 100  # USER_HZ on Android

def pids():
    """Sedir's main process and the WebView renderers it started (sandboxed_process*)."""
    out = adb("shell", "ps", "-A", "-o", "PID,NAME")
    main, rend = None, []
    for line in out.splitlines()[1:]:
        parts = line.split()
        if len(parts) < 2: continue
        if parts[1] == PKG: main = parts[0]
        elif "sandboxed_process" in parts[1] or parts[1].startswith("webview_zygote"): rend.append(parts[0])
    return main, rend

def ticks(pid):
    s = adb("shell", "cat", "/proc/%s/stat" % pid)
    m = re.search(r"\) \S+ (.*)", s)
    if not m: return None
    f = m.group(1).split()
    return int(f[11]) + int(f[12])   # utime, stime (fields 14, 15)

def load():
    main, rend = pids()
    t0 = time.time(); a = ticks(main); r0 = {p: ticks(p) for p in rend}
    time.sleep(SECS)
    b = ticks(main); r1 = {p: ticks(p) for p in rend}; wall = time.time() - t0
    own = (b - a) / HZ / wall * 100 if a is not None and b is not None else float("nan")
    web = sum((r1[p] - r0[p]) for p in rend if r0.get(p) is not None and r1.get(p) is not None) / HZ / wall * 100
    return own, web

cores = adb("shell", "nproc").strip()
print("cores %s, %.0f s per sample, %% of one core" % (cores, SECS))
print("%-10s %12s %12s %12s %12s" % ("theme", "sedir on", "webview on", "sedir off", "webview off"))
for t in THEMES:
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--es", "themeid", t); time.sleep(6)
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--ez", "tubeshow", "true"); time.sleep(20)
    on = load()
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--ez", "tubeshow", "false"); time.sleep(8)
    off = load()
    print("%-10s %11.1f%% %11.1f%% %11.1f%% %11.1f%%" % (t, on[0], on[1], off[0], off[1]))
adb("shell", "am", "start", "-n", PKG + "/.MainActivity", "--ez", "tubeshow", "true")
