"""Builds the Sedir theme gallery for sedir.brand35.com/galeri/.

    python tools/galeri/build.py [--site PATH]

Writes gallery/out/galeri/ (upload this folder into the site root):
  index.json              every theme: name, type, colours, preview, and for packs the file, size and SHA-256
  onizleme/<id>.webp      1280x720 previews
  paketler/<id>.sedirtema installable packs (deterministic zips, so the hash only changes with the content)
  + the page and API from gallery/site/

Sources: the built-in themes (home/src/main/assets/themes, previews from the public site), the example packs
(examples/themes) and approved community packs (gallery/community/<id>.sedirtema + <id>.json).
"""
import colorsys, hashlib, io, json, os, shutil, sys, zipfile
from datetime import date
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
SITE_DEFAULT = r'C:/Users/egeme/Documents/Codex/2026-12-13/imdi-a-mda-bulunan-xiaomi-mi/outputs/Brand35/sedir.brand35.com'
OUT = os.path.join(ROOT, 'gallery', 'out', 'galeri')
MIN_VERSION = 13                       # 1.1.0-beta12 is the first build with the gallery

# Built-in themes: what kind of scene each one is
TYPES = {
    'animasyon': ['anadolu', 'caz', 'depo', 'disko', 'flyer', 'kaset', 'lazer', 'moduler', 'pikap', 'safak'],
    'sanat': ['fragman', 'moai', 'reaktor', 'tekillik', 'teras'],
    'video': ['heykel', 'sinema'],
    'fotograf': ['kokpit', 'sinaps'],
}
LABELS = {
    'types': {'animasyon': ['Animasyon', 'Animated'], 'sanat': ['Sanat', 'Art'], 'video': ['Video', 'Video'],
              'fotograf': ['Fotoğraf', 'Photo'], 'minimal': ['Minimal', 'Minimal']},
    'families': {'kirmizi': ['Kırmızı', 'Red', '#e5484d'], 'turuncu': ['Turuncu', 'Orange', '#f2853d'],
                 'sari': ['Sarı', 'Yellow', '#f2c94c'], 'yesil': ['Yeşil', 'Green', '#3dbf7a'],
                 'mavi': ['Mavi', 'Blue', '#3d8ef2'], 'mor': ['Mor', 'Purple', '#9a6cf2'],
                 'pembe': ['Pembe', 'Pink', '#f26ca8'], 'notr': ['Nötr', 'Neutral', '#9a948c']},
}
ADDED = {'murekkep': '2026-12-13', 'gece-otobani': '2026-12-14', 'hat-varak': '2026-12-14', 'kapadokya': '2026-12-14',
         'kuzey-isiklari': '2026-12-14', 'sinema': '2026-12-16'}


def family(rgb):
    h, s, v = colorsys.rgb_to_hsv(*(c / 255 for c in rgb))
    if s < .28 or v < .16:
        return 'notr'
    d = h * 360
    for name, lo, hi in (('kirmizi', 345, 360), ('kirmizi', 0, 14), ('turuncu', 14, 42), ('sari', 42, 70),
                         ('yesil', 70, 170), ('mavi', 170, 250), ('mor', 250, 290), ('pembe', 290, 345)):
        if lo <= d < hi:
            return name
    return 'notr'


def palette(img):
    """Three hex colours that carry the picture, its colour families and whether it is dark or light."""
    small = img.convert('RGB').resize((160, 90))
    q = small.quantize(8, method=Image.Quantize.MEDIANCUT)
    pal = q.getpalette()[:24]
    counts = sorted(q.getcolors(), reverse=True)
    cols = []
    for n, i in counts:
        rgb = tuple(pal[i * 3:i * 3 + 3])
        h, s, v = colorsys.rgb_to_hsv(*(c / 255 for c in rgb))
        cols.append((n * (.35 + s) * (.4 + v), n, rgb))    # vivid colours count more than dark filler
    cols.sort(reverse=True)
    top = [c[2] for c in cols[:3]]
    total = sum(n for n, _ in counts)
    fam = {}
    for n, i in counts:
        f = family(tuple(pal[i * 3:i * 3 + 3]))
        if f != 'notr':
            fam[f] = fam.get(f, 0) + n / total
    fams = [f for f, share in sorted(fam.items(), key=lambda x: -x[1]) if share > .06][:3] or ['notr']
    from PIL import ImageStat
    lum = ImageStat.Stat(small.convert('L')).mean[0] / 255
    return ['#%02x%02x%02x' % c for c in top], fams, 'koyu' if lum < .42 else 'acik'


def with_accent(meta, cols, fams):
    """The theme's accent is the colour people remember it by: it leads the swatches and the families."""
    acc = meta.get('colors', {}).get('accent')
    if not acc:
        return cols, fams
    rgb = Image.new('RGB', (1, 1), acc[:7]).getpixel((0, 0))
    f = family(rgb)
    fams = ([f] if f != 'notr' else []) + [x for x in fams if x != f and x != 'notr']
    return ['#%02x%02x%02x' % rgb] + cols[:2], fams[:3] or ['notr']


def write_preview(src_img, dest):
    im = src_img.convert('RGB')
    w, h = im.size
    if w / h > 16 / 9:
        nw = round(h * 16 / 9); im = im.crop(((w - nw) // 2, 0, (w - nw) // 2 + nw, h))
    elif w / h < 16 / 9:
        nh = round(w * 9 / 16); im = im.crop((0, (h - nh) // 2, w, (h - nh) // 2 + nh))
    im = im.resize((1280, 720), Image.LANCZOS)
    im.save(dest, 'WEBP', quality=90, method=6)
    return im


def pack_zip(folder, dest):
    """A deterministic .sedirtema: sorted names, fixed dates, no source notes."""
    files = []
    for d, _, fs in os.walk(folder):
        for f in fs:
            rel = os.path.relpath(os.path.join(d, f), folder).replace('\\', '/')
            if rel.split('/')[0] in ('kaynak', 'source') or f.startswith('.') or f.lower().endswith('.md'):
                continue
            files.append(rel)
    with zipfile.ZipFile(dest, 'w', zipfile.ZIP_DEFLATED) as z:
        for rel in sorted(files):
            info = zipfile.ZipInfo(rel, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_STORED if rel.endswith(('.mp4', '.webm', '.jpg', '.webp', '.png')) else zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            with open(os.path.join(folder, rel), 'rb') as f:
                z.writestr(info, f.read())


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def first_picture(theme_dir, meta):
    bg = meta.get('background', {})
    for key in ('poster',):
        if bg.get(key) and os.path.isfile(os.path.join(theme_dir, bg[key])):
            return Image.open(os.path.join(theme_dir, bg[key]))
    for f in bg.get('files', []) if bg.get('type') == 'photos' else []:
        if os.path.isfile(os.path.join(theme_dir, f)):
            return Image.open(os.path.join(theme_dir, f))
    for f in ('preview.jpg', 'preview.webp', 'preview.png'):
        if os.path.isfile(os.path.join(theme_dir, f)):
            return Image.open(os.path.join(theme_dir, f))
    return None


def color_card(meta):
    """A preview for a pack with no picture: its own background colours and accent."""
    from PIL import ImageDraw
    bg, cols = meta.get('background', {}), meta.get('colors', {})
    a = bg.get('color', '#16161a'); b = bg.get('color2', a)
    im = Image.new('RGB', (1280, 720))
    ca, cb = Image.new('RGB', (1, 1), a).getpixel((0, 0)), Image.new('RGB', (1, 1), b).getpixel((0, 0))
    for y in range(720):
        t = y / 719
        ImageDraw.Draw(im).line([(0, y), (1280, y)], tuple(round(ca[i] + (cb[i] - ca[i]) * t) for i in range(3)))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((470, 250, 810, 290), 20, fill=cols.get('accent', '#c9a66b'))
    d.rounded_rectangle((410, 330, 870, 350), 10, fill=cols.get('text', '#f4efe6'))
    return im


def main():
    site = sys.argv[sys.argv.index('--site') + 1] if '--site' in sys.argv else SITE_DEFAULT
    shutil.rmtree(OUT, ignore_errors=True)
    os.makedirs(os.path.join(OUT, 'onizleme')); os.makedirs(os.path.join(OUT, 'paketler'))
    themes = []
    kind_of = {t: k for k, ids in TYPES.items() for t in ids}
    # built-ins: the folder id may differ from the public id (safak lives in themes/safak)
    for d in sorted(os.listdir(os.path.join(ROOT, 'home/src/main/assets/themes'))):
        meta = json.load(open(os.path.join(ROOT, 'home/src/main/assets/themes', d, 'theme.json'), encoding='utf-8'))
        tid = meta['id']
        src = os.path.join(site, tid + '.webp')
        if not os.path.isfile(src):
            raise SystemExit('no preview for built-in theme %s: expected %s' % (tid, src))
        im = write_preview(Image.open(src), os.path.join(OUT, 'onizleme', tid + '.webp'))
        cols, fams, tone = palette(im)
        cols, fams = with_accent(meta, cols, fams)
        themes.append({'id': tid, 'name': meta['name'], 'author': meta.get('author', 'Sedir'), 'source': 'builtin',
                       'type': kind_of.get(tid, 'animasyon'), 'colors': cols, 'families': fams, 'tone': tone,
                       'preview': 'onizleme/%s.webp' % tid, 'license': meta.get('license', ''), 'added': ADDED.get(tid, '2026-12-06')})
    packs = [os.path.join(ROOT, 'examples/themes', d) for d in sorted(os.listdir(os.path.join(ROOT, 'examples/themes')))
             if os.path.isfile(os.path.join(ROOT, 'examples/themes', d, 'theme.json'))]
    for folder in packs:
        meta = json.load(open(os.path.join(folder, 'theme.json'), encoding='utf-8'))
        tid = meta['id']
        dest = os.path.join(OUT, 'paketler', tid + '.sedirtema')
        pack_zip(folder, dest)
        pic = first_picture(folder, meta) or color_card(meta)
        im = write_preview(pic, os.path.join(OUT, 'onizleme', tid + '.webp'))
        cols, fams, tone = palette(im)
        cols, fams = with_accent(meta, cols, fams)
        bgt = meta.get('background', {}).get('type')
        themes.append({'id': tid, 'name': meta['name'], 'author': meta.get('author', 'Sedir'), 'source': 'pack',
                       'type': {'video': 'video', 'photos': 'fotograf'}.get(bgt, 'minimal'), 'colors': cols, 'families': fams,
                       'tone': tone, 'preview': 'onizleme/%s.webp' % tid, 'file': 'paketler/%s.sedirtema' % tid,
                       'size': os.path.getsize(dest), 'sha256': sha256(dest), 'license': meta.get('license', ''),
                       'added': ADDED.get(tid, str(date.today())), 'minVersion': MIN_VERSION})
    # approved community packs: gallery/community/<id>.sedirtema with <id>.json (written by onayla.py)
    cdir = os.path.join(ROOT, 'gallery', 'community')
    for f in sorted(os.listdir(cdir)):
        if not f.endswith('.json'):
            continue
        entry = json.load(open(os.path.join(cdir, f), encoding='utf-8'))
        tid = entry['id']
        shutil.copy(os.path.join(cdir, tid + '.sedirtema'), os.path.join(OUT, 'paketler', tid + '.sedirtema'))
        shutil.copy(os.path.join(cdir, tid + '.webp'), os.path.join(OUT, 'onizleme', tid + '.webp'))
        entry.update({'source': 'pack', 'file': 'paketler/%s.sedirtema' % tid, 'preview': 'onizleme/%s.webp' % tid,
                      'size': os.path.getsize(os.path.join(OUT, 'paketler', tid + '.sedirtema')),
                      'sha256': sha256(os.path.join(OUT, 'paketler', tid + '.sedirtema')), 'minVersion': MIN_VERSION, 'community': True})
        themes.append(entry)
    ids = [t['id'] for t in themes]
    if len(ids) != len(set(ids)):
        raise SystemExit('duplicate theme id in the gallery')
    index = {'v': 1, 'updated': str(date.today()), 'base': 'https://sedir.brand35.com/galeri/', 'labels': LABELS, 'themes': themes}
    with open(os.path.join(OUT, 'index.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(index, f, ensure_ascii=False, separators=(',', ':'))
    # the page and the API
    sdir = os.path.join(ROOT, 'gallery', 'site')
    for d, _, fs in os.walk(sdir):
        for f in fs:
            rel = os.path.relpath(os.path.join(d, f), sdir)
            os.makedirs(os.path.dirname(os.path.join(OUT, rel)) or OUT, exist_ok=True)
            shutil.copy(os.path.join(d, f), os.path.join(OUT, rel))
    print('%d themes (%d packs) -> %s' % (len(themes), sum(t['source'] == 'pack' for t in themes), OUT))


if __name__ == '__main__':
    main()
