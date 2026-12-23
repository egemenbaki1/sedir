"""Lists the English texts a language table does not translate yet.

    python scripts/i18n-eksik.py de            # coverage and the missing texts
    python scripts/i18n-eksik.py de --json     # the missing texts as a table to fill in

Texts come from L.t("Türkçe", "English") calls whose both arguments are plain string literals;
the table is home/src/main/assets/i18n/<language>.json (keys are the English texts).
"""
import glob, io, json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAT = re.compile(r'L\.t\(\s*"((?:[^"\\]|\\.)*)"\s*,\s*"((?:[^"\\]|\\.)*)"\s*\)')


def texts():
    out = set()
    for f in glob.glob(os.path.join(ROOT, 'home/src/main/java/app/sedir/home/*.java')):
        s = io.open(f, encoding='utf-8').read()
        out.update(json.loads('"' + m.group(2) + '"') for m in PAT.finditer(s))
    return out


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    lang = sys.argv[1] if len(sys.argv) > 1 else 'de'
    path = os.path.join(ROOT, 'home/src/main/assets/i18n', lang + '.json')
    table = json.load(io.open(path, encoding='utf-8')) if os.path.exists(path) else {}
    all_ = texts()
    missing = sorted(t for t in all_ if not str(table.get(t, '')).strip())
    if '--json' in sys.argv:
        print(json.dumps({t: '' for t in missing}, ensure_ascii=False, indent=1))
        return
    done = len(all_) - len(missing)
    print('%s: %d / %d (%.1f%%)' % (lang, done, len(all_), 100.0 * done / max(1, len(all_))))
    for t in missing:
        print('  ' + t)
    sys.exit(1 if missing else 0)


if __name__ == '__main__':
    main()
