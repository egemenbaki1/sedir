"""Security check for a theme sent to the gallery. Nothing in the file is run.

    python tools/galeri/denetle.py THEME.sedirtema

Checks, in order: the zip itself (names, count, sizes, compression ratio, links), that every file is what its name
says (magic bytes) and opens (images decode, videos probe, fonts parse), theme.json (no web addresses, sane values),
and finally the TV's own importer (GalleryPacksTest with SEDIR_CHECK). Exit code 0 means it may be published.
"""
import io, json, os, re, struct, subprocess, sys, tempfile, zipfile
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
MAX_TOTAL, MAX_VIDEO, MAX_ENTRIES = 30_000_000, 20_000_000, 512
ALLOWED = {'json', 'jpg', 'jpeg', 'png', 'webp', 'mp4', 'webm', 'ttf', 'otf', 'txt'}
MAGIC = {'jpg': [b'\xff\xd8\xff'], 'jpeg': [b'\xff\xd8\xff'], 'png': [b'\x89PNG\r\n\x1a\n'], 'webp': [b'RIFF'],
         'webm': [b'\x1aE\xdf\xa3'], 'ttf': [b'\x00\x01\x00\x00', b'true'], 'otf': [b'OTTO']}
problems, notes = [], []


def bad(msg): problems.append(msg)


def check(path):
    if os.path.getsize(path) > MAX_TOTAL:
        bad('dosya 30 MB’tan büyük')
        return
    try:
        z = zipfile.ZipFile(path)
    except zipfile.BadZipFile:
        bad('zip değil'); return
    infos = z.infolist()
    if len(infos) > MAX_ENTRIES: bad('çok fazla dosya: %d' % len(infos))
    total, names = 0, set()
    for i in infos:
        n = i.filename
        if n.endswith('/'): continue
        if n in names: bad('aynı ad iki kez: ' + n)
        names.add(n)
        if '..' in n or n.startswith('/') or '\\' in n or ':' in n or '\x00' in n: bad('geçersiz ad: ' + n)
        if (i.external_attr >> 16) & 0o170000 == 0o120000: bad('sembolik bağlantı: ' + n)
        if i.flag_bits & 0x1: bad('şifreli dosya: ' + n)
        ext = n.rsplit('.', 1)[-1].lower() if '.' in n else ''
        if ext not in ALLOWED: bad('izin verilmeyen tür: ' + n)
        total += i.file_size
        if i.compress_size and i.file_size / i.compress_size > 200: bad('şüpheli sıkıştırma oranı (zip bombası?): ' + n)
        if ext in ('mp4', 'webm') and i.file_size > MAX_VIDEO: bad('video 20 MB’tan büyük: ' + n)
    if total > MAX_TOTAL: bad('açılınca 30 MB’tan büyük')
    if problems: return
    for n in sorted(names):
        data = z.read(n)
        ext = n.rsplit('.', 1)[-1].lower()
        if ext in MAGIC and not any(data.startswith(m) for m in MAGIC[ext]): bad('içerik adıyla uyuşmuyor: ' + n)
        if ext == 'webp' and data[8:12] != b'WEBP': bad('webp değil: ' + n)
        if ext == 'mp4' and data[4:8] != b'ftyp': bad('mp4 değil: ' + n)
        if ext in ('jpg', 'jpeg', 'png', 'webp'):
            try:
                im = Image.open(io.BytesIO(data)); im.verify()
                im = Image.open(io.BytesIO(data)); w, h = im.size
                if w * h > 8192 * 8192: bad('görsel çok büyük: %s %dx%d' % (n, w, h))
            except Exception as e: bad('görsel açılmıyor: %s (%s)' % (n, e))
        if ext in ('mp4', 'webm'):
            with tempfile.NamedTemporaryFile(suffix='.' + ext, delete=False) as t: t.write(data)
            try:
                o = subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=codec_type,codec_name,width,height:format=duration',
                                    '-of', 'json', t.name], capture_output=True, text=True, timeout=60)
                j = json.loads(o.stdout or '{}')
                v = [s for s in j.get('streams', []) if s.get('codec_type') == 'video']
                if o.returncode or not v: bad('video çözülemiyor: ' + n)
                else:
                    s = v[0]
                    if s.get('codec_name') not in ('h264', 'hevc', 'vp9', 'av1', 'vp8'): bad('desteklenmeyen video kodeği: %s %s' % (n, s.get('codec_name')))
                    if (s.get('width') or 0) > 3840 or (s.get('height') or 0) > 2160: bad('video 4K’dan büyük: ' + n)
                    notes.append('%s %s %sx%s %ss' % (n, s.get('codec_name'), s.get('width'), s.get('height'), j.get('format', {}).get('duration', '?')[:5]))
            except Exception as e: bad('video denetlenemedi: %s (%s)' % (n, e))
            finally: os.unlink(t.name)
        if ext in ('ttf', 'otf') and len(data) > 4:
            num = struct.unpack('>H', data[4:6])[0]
            if not 1 <= num <= 64: bad('yazı tipi bozuk görünüyor: ' + n)
        if ext in ('json', 'txt'):
            try: text = data.decode('utf-8')
            except UnicodeDecodeError: bad('metin UTF-8 değil: ' + n); continue
            if re.search(r'https?://|javascript:|<script', text, re.I) and n == 'theme.json': bad('theme.json web adresi ya da betik içeriyor')
    if 'theme.json' not in names: bad('theme.json yok'); return
    try:
        meta = json.loads(z.read('theme.json').decode('utf-8'))
    except Exception as e:
        bad('theme.json bozuk: %s' % e); return
    tid = str(meta.get('id', ''))
    if not re.fullmatch(r'[a-z0-9-]{2,32}', tid): bad('kimlik geçersiz: ' + tid)
    notes.append('kimlik %s · ad %s · lisans %s · yazar %s' % (tid, json.dumps(meta.get('name'), ensure_ascii=False), meta.get('license', '-'), meta.get('author', '-')))
    if not meta.get('license'): notes.append('UYARI: lisans yazılmamış; yayınlamadan önce gönderene sor')


def java(path):
    env = dict(os.environ, SEDIR_CHECK=os.path.abspath(path))
    if not env.get('JAVA_HOME'):   # Android Studio's bundled JDK, as in the build notes
        for jbr in (r'C:/Program Files/Android/Android Studio/jbr', '/Applications/Android Studio.app/Contents/jbr/Contents/Home'):
            if os.path.isdir(jbr): env['JAVA_HOME'] = jbr; break
    if not env.get('ANDROID_HOME') and os.environ.get('LOCALAPPDATA'):
        env['ANDROID_HOME'] = os.path.join(os.environ['LOCALAPPDATA'], 'Android', 'Sdk')
    gw = os.path.join(ROOT, 'gradlew.bat' if os.name == 'nt' else 'gradlew')
    o = subprocess.run([gw, '-q', ':home:testDebugUnitTest', '--tests', 'app.sedir.home.GalleryPacksTest', '--rerun'],
                       cwd=ROOT, env=env, capture_output=True, text=True, timeout=900)
    out = o.stdout + o.stderr
    xml = os.path.join(ROOT, 'home/build/test-results/testDebugUnitTest/TEST-app.sedir.home.GalleryPacksTest.xml')
    log = open(xml, encoding='utf-8').read() if os.path.isfile(xml) else ''
    if o.returncode != 0 or 'SEDIR_CHECK OK' not in log:
        m = re.search(r'AssertionError: (.+)', log + out)
        bad('TV doğrulayıcısı reddetti: ' + (m.group(1)[:300] if m else out[-400:]))
    else:
        notes.append('TV doğrulayıcısı: ' + re.search(r'SEDIR_CHECK OK (.+)', log).group(1))


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    if len(sys.argv) != 2: raise SystemExit(__doc__)
    f = sys.argv[1]
    check(f)
    if not problems: java(f)
    for n in notes: print('  · ' + n)
    if problems:
        print('REDDEDİLDİ (%d sorun):' % len(problems))
        for p in problems: print('  ✗ ' + p)
        sys.exit(1)
    print('GEÇTİ: yayınlamak için  python tools/galeri/onayla.py ' + f)
