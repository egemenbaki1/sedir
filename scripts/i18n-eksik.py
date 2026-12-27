"""Lists the English texts a language table does not translate yet.

    python scripts/i18n-eksik.py de            # coverage and the missing texts
    python scripts/i18n-eksik.py de --json     # the missing texts as a table to fill in

Texts come from L.t("Türkçe", "English") calls whose both arguments are plain string literals;
the table is home/src/main/assets/i18n/<language>.json (keys are the English texts); a table that
is not complete yet stays in home/i18n/ and moves into assets once it reaches 100%.
"""
import glob, io, json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAT = re.compile(r'L\.t\(\s*"((?:[^"\\]|\\.)*)"\s*,\s*"((?:[^"\\]|\\.)*)"\s*\)')


def texts():
    out = set()
    for f in glob.glob(os.path.join(ROOT, 'home/src/main/java/app/sedir/home/*.java')):
        s = io.open(f, encoding='utf-8').read()
        out.update(json.loads('"' + m.group(2) + '"') for m in PAT.finditer(s))
    out.discard('')
    return out


def shape(s):
    """What a translation must keep: the spaces around the text (it is glued to other text) and its lines."""
    return (len(s) - len(s.lstrip(' ')), len(s) - len(s.rstrip(' ')), s.count('\n'))


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    lang = sys.argv[1] if len(sys.argv) > 1 else 'de'
    path = os.path.join(ROOT, 'home/src/main/assets/i18n', lang + '.json')
    if not os.path.exists(path):   # a table still being written lives outside the APK
        path = os.path.join(ROOT, 'home/i18n', lang + '.json')
    table = json.load(io.open(path, encoding='utf-8')) if os.path.exists(path) else {}
    all_ = texts()
    missing = sorted(t for t in all_ if not str(table.get(t, '')).strip())
    if '--json' in sys.argv:
        print(json.dumps({t: '' for t in missing}, ensure_ascii=False, indent=1))
        return
    bad = sorted(k for k, v in table.items() if str(v).strip() and shape(k) != shape(v))
    for k in bad:
        print('spaces or lines differ: %r -> %r' % (k, table[k]))
    done = len(all_) - len(missing)
    print('%s: %d / %d (%.1f%%)' % (lang, done, len(all_), 100.0 * done / max(1, len(all_))))
    for t in missing:
        print('  ' + t)
    sys.exit(1 if missing or bad else 0)


if __name__ == '__main__':
    main()
