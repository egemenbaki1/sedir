"""Rebuilds a shipped wallpaper at 3840x2160 from its Commons original, keeping the shipped framing.

    python -I tools/walls/hizala.py ORIGINALS_DIR [w00 w03 ...]

ORIGINALS_DIR holds wNN.jpg as downloaded from Commons (see docs/WALLPAPER-CREDITS.md). For each one the script finds
where the current home/src/main/assets/walls/wNN.jpg was cut from (scale and position, by a coarse-to-fine search),
cuts the same 16:9 window from the original, scales it to 3840x2160 with Lanczos and writes a JPEG (q92, 4:4:4).
A window narrower than 3840 px in the original is not enlarged: the file is left as it is and reported.
"""
import os, sys
import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
WALLS = os.path.join(ROOT, 'home', 'src', 'main', 'assets', 'walls')
Image.MAX_IMAGE_PIXELS = 200_000_000


def gray(im, size):
    return np.asarray(im.convert('L').resize(size, Image.BILINEAR), dtype=np.float32)


def search(orig, cur):
    """(x, y, w) of the 16:9 window in orig that looks most like cur, in orig pixels."""
    W, H = orig.size
    small = 480.0 / W
    o = gray(orig, (480, round(H * small)))
    best = None
    for cw in np.linspace(W * 0.45, W, 56):
        if cw * 9 / 16 > H: continue
        tw, th = round(cw * small), round(cw * 9 / 16 * small)
        t = gray(cur, (tw, th))
        t = (t - t.mean()) / (t.std() + 1e-6)
        for y in range(0, o.shape[0] - th + 1, 2):
            for x in range(0, o.shape[1] - tw + 1, 2):
                p = o[y:y + th, x:x + tw]
                d = float(np.mean(((p - p.mean()) / (p.std() + 1e-6) - t) ** 2))
                if best is None or d < best[0]: best = (d, x / small, y / small, cw)
    d, x, y, cw = best
    # refine at a finer scale around the coarse answer
    fine = 1440.0 / W
    o = gray(orig, (1440, round(H * fine)))
    for cw2 in np.linspace(cw * 0.97, min(W, cw * 1.03), 13):
        if cw2 * 9 / 16 > H: continue
        tw, th = round(cw2 * fine), round(cw2 * 9 / 16 * fine)
        t = gray(cur, (tw, th)); t = (t - t.mean()) / (t.std() + 1e-6)
        cx, cy = round(x * fine), round(y * fine)
        for yy in range(max(0, cy - 8), min(o.shape[0] - th, cy + 8) + 1):
            for xx in range(max(0, cx - 8), min(o.shape[1] - tw, cx + 8) + 1):
                p = o[yy:yy + th, xx:xx + tw]
                dd = float(np.mean(((p - p.mean()) / (p.std() + 1e-6) - t) ** 2))
                if dd < best[0]: best = (dd, xx / fine, yy / fine, cw2)
    return best


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    src = sys.argv[1]
    names = sys.argv[2:] or sorted(f[:-4] for f in os.listdir(src) if f.endswith('.jpg'))
    for n in names:
        orig = Image.open(os.path.join(src, n + '.jpg'))
        orig.load()
        cur = Image.open(os.path.join(WALLS, n + '.jpg')).convert('RGB')
        d, x, y, cw = search(orig, cur)
        ch = cw * 9 / 16
        print('%s  original %dx%d  window x=%d y=%d %dx%d  fit %.3f' % (n, orig.size[0], orig.size[1], x, y, cw, ch, d), end='  ')
        if d > 0.25:
            print('-> framing not found, skipped'); continue
        if cw < 3840 * 0.98:
            print('-> window only %d px wide, kept as is' % cw); continue
        out = orig.convert('RGB').crop((round(x), round(y), round(x + cw), round(y + ch))).resize((3840, 2160), Image.LANCZOS)
        exif = orig.info.get('icc_profile')
        out.save(os.path.join(WALLS, n + '.jpg'), 'JPEG', quality=92, subsampling=0, optimize=True, **({'icc_profile': exif} if exif else {}))
        print('-> 3840x2160, %.1f MB' % (os.path.getsize(os.path.join(WALLS, n + '.jpg')) / 1e6))
