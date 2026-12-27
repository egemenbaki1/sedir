"""Sedir 'Sinema' projector beam: a seamless 12 s loop (30 fps) written to stdout as 16-bit RGB frames.

    python render.py WIDTH HEIGHT video            > raw frames (see encode.sh)
    python render.py WIDTH HEIGHT still N out.png  one 8-bit frame, for checking

Drawn in floating point and dithered by one 8-bit step with a fixed pattern, so the dark gradient stays smooth
even when a TV's HDMI path truncates 10-bit video to 8 bits, and the pattern costs almost no bitrate.
"""
import sys
import numpy as np

W, H, FPS, SEC = int(sys.argv[1]), int(sys.argv[2]), 30, 12
N = FPS * SEC
k = W / 1920.0                                    # the design is measured on 1920x1080
mode = sys.argv[3] if len(sys.argv) > 3 else 'video'
f32 = np.float32
rng = np.random.default_rng(7)
ys = (np.arange(H, dtype=f32) + .5) / k
xs = (np.arange(W, dtype=f32) + .5) / k
X, Y = np.meshgrid(xs, ys)
half = (.53 * (Y + 190)).astype(f32)             # the cone's half width
u = np.abs(X - 960) / half
core = np.exp(-(u / .70) ** 3).astype(f32)
glow = np.exp(-(u / 1.65) ** 2).astype(f32)
cy = (np.interp(Y, [0, 60, 180, 360, 540, 720, 900, 1080], [66, 86, 104, 85, 60, 47, 31, 17]) / 255.).astype(f32)
gy = np.interp(Y, [0, 300, 700, 1080], [.002, .008, .014, .012]).astype(f32)
warm = np.clip(Y / 1080, 0, 1)                    # deeper down the light turns redder
tint = np.stack([np.ones_like(warm), .83 - .15 * warm, .60 - .13 * warm], -1).astype(f32)
vign = (1 - .35 * (((X - 960) / 960) ** 2 + ((Y - 540) / 700) ** 2)).astype(f32)


def noise(sh, scale, seed):                       # smooth value noise (three box blurs)
    from numpy.lib.stride_tricks import sliding_window_view as sw
    r = np.random.default_rng(seed).random((sh[0] // scale + 3, sh[1] // scale + 3)).astype(f32)
    big = np.kron(r, np.ones((scale, scale), f32))
    p = scale // 2 * 2 + 1
    for _ in range(3):
        big = np.pad(big, ((p // 2, p // 2), (0, 0)), mode='wrap'); big = sw(big, p, 0).mean(-1)
        big = np.pad(big, ((0, 0), (p // 2, p // 2)), mode='wrap'); big = sw(big, p, 1).mean(-1)
    return big.astype(f32)


# mist drifts on a closed circle and the rays slide back and forth, so frame N equals frame 0
TH, TW = H + int(160 * k), W + int(160 * k)
mist = noise((TH, TW), int(150 * k), 3)
mist = (mist - mist.mean()) / (mist.std() + 1e-6)
streak = noise((1, TW + int(400 * k)), int(28 * k), 5)[0]
streak = (streak - streak.mean()) / (streak.std() + 1e-6)
dither = ((np.random.default_rng(1000).random((H, W, 3), f32) - .5) / 255.).astype(f32)

P = 140                                           # dust
px, py = rng.uniform(250, 1670, P), rng.uniform(-20, 1100, P)
pr = rng.uniform(.55, 1.6, P); pa = rng.uniform(6, 55, P); pb = rng.uniform(3, 26, P)
pk = rng.choice([1, 1, 2], P); ph = rng.uniform(0, 2 * np.pi, P); tw = rng.uniform(0, 2 * np.pi, P)
pfall = rng.choice([0, 1], P, p=[.4, .6])        # most fall one screen per loop, wrapping top to bottom


def frame(i):
    t = i / N
    a = 2 * np.pi * t
    ox, oy = int((80 + 70 * np.cos(a)) * k), int((80 + 70 * np.sin(a)) * k)
    m = mist[oy:oy + H, ox:ox + W]
    sx = int((200 + 160 * np.sin(a)) * k)
    rays = streak[np.clip(((X - 960) / half * 260 + 960 + 200) * k, 0, len(streak) - 1 - sx).astype(np.int32) + sx]
    beam = cy * core * (1 + .045 * m + .04 * rays) + gy * glow * (1 + .25 * m)
    img = beam[..., None] * tint + (np.array([3, 2.4, 1.8], f32) / 255.) * vign[..., None]
    dx = px + pa * np.cos(pk * a + ph)
    dy = (py + pb * np.sin(pk * a + ph) + pfall * t * 1120) % 1120 - 20
    lit = np.interp(dy, [0, 180, 600, 1080], [.9, 1, .75, .45]) * np.exp(-(np.abs(dx - 960) / (.53 * (dy + 190)) / .95) ** 4)
    bright = lit * (.55 + .45 * np.sin(2 * a * pk + tw) ** 2)
    for x0, y0, r0, b0 in zip(dx * k, dy * k, pr * k, bright):   # dust is lit only inside the beam
        if b0 < .02:
            continue
        R = int(r0 * 3) + 2
        xi, yi = int(x0), int(y0)
        x1, x2, y1, y2 = max(0, xi - R), min(W, xi + R + 1), max(0, yi - R), min(H, yi + R + 1)
        if x1 >= x2 or y1 >= y2:
            continue
        gx, gy2 = np.meshgrid(np.arange(x1, x2) + .5 - x0, np.arange(y1, y2) + .5 - y0)
        spot = np.exp(-(gx * gx + gy2 * gy2) / (2 * r0 * r0)) * b0 * .55
        img[y1:y2, x1:x2] += (spot[..., None] * np.array([1, .9, .74])).astype(f32)
    img = np.clip(img, 0, 1) + dither
    return (np.clip(img, 0, 1) * 65535 + .5).astype('<u2')


def _bytes(i):
    return frame(i).tobytes()


if __name__ == '__main__':
    if mode == 'still':
        from PIL import Image
        Image.fromarray((frame(int(sys.argv[4])) >> 8).astype(np.uint8)).save(sys.argv[5])
    else:
        import multiprocessing as mp
        out = sys.stdout.buffer
        with mp.Pool(4) as pool:
            for i, b in enumerate(pool.imap(_bytes, range(N))):
                out.write(b)
                if i % 60 == 0:
                    print('frame', i, file=sys.stderr, flush=True)
