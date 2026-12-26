#!/usr/bin/env python3
"""Drops scripts Sedir never shows (Cyrillic and the rest) from the bundled fonts, in place, to shrink the APK.

Keeps Latin (Turkish, Western and Central European, Vietnamese), Greek, punctuation, currency, arrows, math,
box and geometric shapes, symbols and dingbats, with every layout feature, name and hint. Text in a dropped
script (a video title in Cyrillic) still shows: Android draws missing letters with the system font.
Fonts whose licence reserves their name (OFL "Reserved Font Name") are left as they are: a changed copy
would have to be renamed. Usage: python scripts/yazi-inceltme.py [--dry]
"""
import glob, os, sys
from fontTools import subset
from fontTools.ttLib import TTFont

KEEP = [(0x0000, 0x024F), (0x0250, 0x02FF), (0x0300, 0x036F), (0x0370, 0x03FF), (0x1E00, 0x1EFF),
        (0x2000, 0x206F), (0x2070, 0x209F), (0x20A0, 0x20CF), (0x2100, 0x214F), (0x2150, 0x218F),
        (0x2190, 0x21FF), (0x2200, 0x22FF), (0x2300, 0x23FF), (0x2500, 0x27BF), (0xFB00, 0xFB06), (0xFFFD, 0xFFFD)]

def reserved(font):
    n = font['name']
    return any('Reserved Font Name' in (n.getDebugName(i) or '') for i in (0, 13))

def main():
    dry = '--dry' in sys.argv
    here = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'home', 'src', 'main', 'assets', 'fonts')
    before = after = 0
    for f in sorted(glob.glob(os.path.join(here, '*.ttf'))):
        font = TTFont(f)
        if reserved(font):
            continue
        cmap = font.getBestCmap()
        keep = [c for c in cmap if any(a <= c <= b for a, b in KEEP)]
        if len(keep) == len(cmap):
            continue
        opts = subset.Options()
        opts.layout_features = ['*']
        opts.name_IDs = ['*']
        opts.name_languages = ['*']
        opts.notdef_outline = True
        opts.glyph_names = True
        opts.legacy_kern = True
        opts.hinting = True
        s = subset.Subsetter(opts)
        s.populate(unicodes=keep)
        s.subset(font)
        out = f + '.tmp'
        font.save(out)
        b, a = os.path.getsize(f), os.path.getsize(out)
        before += b; after += a
        print('%-26s %4d -> %4d chars  %8d -> %8d bytes' % (os.path.basename(f), len(cmap), len(keep), b, a))
        if dry: os.remove(out)
        else: os.replace(out, f)
    print('total %d -> %d bytes (%.1f%%)' % (before, after, 100.0 * (after - before) / max(1, before)))

if __name__ == '__main__':
    main()
