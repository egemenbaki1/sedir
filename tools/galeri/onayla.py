"""Adds a theme that passed denetle.py to the gallery's community section.

    python tools/galeri/onayla.py THEME.sedirtema [--yazar "Name shown in the gallery"]

Copies the pack to gallery/community/<id>.sedirtema with a preview and an entry; then run build.py and upload
gallery/out/galeri/ again (its veri/ and bekleyen/ hold only access rules, so the votes on the server stay).
"""
import io, json, os, shutil, subprocess, sys, zipfile
from datetime import date
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
import build  # noqa: E402

if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    if len(sys.argv) < 2: raise SystemExit(__doc__)
    src = sys.argv[1]
    if subprocess.run([sys.executable, os.path.join(os.path.dirname(__file__), 'denetle.py'), src]).returncode:
        raise SystemExit('denetimden geçmedi; yayınlanmadı')
    z = zipfile.ZipFile(src)
    meta = json.loads(z.read('theme.json'))
    tid = meta['id']
    cdir = os.path.join(build.ROOT, 'gallery', 'community')
    with zipfile.ZipFile(src) as zz:
        names = set(zz.namelist())
        bg = meta.get('background', {})
        pic = None
        for cand in [bg.get('poster')] + (bg.get('files', []) if bg.get('type') == 'photos' else []) + ['preview.jpg', 'preview.webp', 'preview.png']:
            if cand and cand in names:
                pic = Image.open(io.BytesIO(zz.read(cand))); break
    im = build.write_preview(pic or build.color_card(meta), os.path.join(cdir, tid + '.webp'))
    cols, fams, tone = build.palette(im)
    cols, fams = build.with_accent(meta, cols, fams)
    author = sys.argv[sys.argv.index('--yazar') + 1] if '--yazar' in sys.argv else meta.get('author', 'Topluluk')
    shutil.copy(src, os.path.join(cdir, tid + '.sedirtema'))
    entry = {'id': tid, 'name': meta.get('name') if isinstance(meta.get('name'), dict) else {'tr': str(meta.get('name')), 'en': str(meta.get('name'))},
             'author': author, 'type': {'video': 'video', 'photos': 'fotograf'}.get(bg.get('type'), 'minimal'), 'colors': cols,
             'families': fams, 'tone': tone, 'license': meta.get('license', ''), 'added': str(date.today())}
    json.dump(entry, open(os.path.join(cdir, tid + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print('eklendi: gallery/community/%s  →  şimdi: python tools/galeri/build.py' % tid)
