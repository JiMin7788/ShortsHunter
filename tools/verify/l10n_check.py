#!/usr/bin/env python3
"""Localization audit for app/src/main/res (docs/05_LOCALIZATION.md §6).

Usage: python tools/verify/l10n_check.py [--locales ko,ja,b+zh+Hans,b+zh+Hant] [--strict-identical]
Checks, per locale dir that is requested:
  - every translatable <string>/<plurals> key of values/ exists (MISSING) and no extra keys (EXTRA)
  - placeholder multiset per key matches the default (PLACEHOLDER)
  - plurals: en needs one+other; ko/ja/zh need other (QUANTITY)
  - CJK/ko value identical to English while containing Latin words → UNTRANSLATED? (warning; error with --strict-identical)
  - non-translatable keys must not appear in locale dirs (EXTRA)
Exit code 1 if any error.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
ALL_LOCALES = ['ko', 'ja', 'b+zh+Hans', 'b+zh+Hant']
PH = re.compile(r'%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[sdfxXc%]')
# Words allowed to stay Latin in every locale (brands, units handled by format strings).
BRANDS = {'ShortsHunter', 'YouTube', 'Shorts', 'Instagram', 'Reels', 'TikTok', 'Android', 'Samsung', 'One', 'UI'}


def load(dir_name):
    """Returns {key: ('string'|'plurals', value_or_dict, translatable)} merged over all strings*.xml in a dir."""
    out = {}
    for path in sorted(glob.glob(os.path.join(RES, dir_name, 'strings*.xml'))):
        tree = ET.parse(path)
        for el in tree.getroot():
            name = el.get('name')
            if name is None:
                continue
            tr = el.get('translatable', 'true') != 'false'
            if el.tag == 'string':
                out[name] = ('string', ''.join(el.itertext()), tr, os.path.basename(path))
            elif el.tag == 'plurals':
                items = {i.get('quantity'): ''.join(i.itertext()) for i in el.findall('item')}
                out[name] = ('plurals', items, tr, os.path.basename(path))
    return out


def placeholders(text):
    return sorted(m.group(0) for m in PH.finditer(text) if m.group(0) != '%%')


def main(argv):
    locales = ALL_LOCALES
    strict = '--strict-identical' in argv
    if '--locales' in argv:
        locales = argv[argv.index('--locales') + 1].split(',')
    base = load('values')
    errors, warnings = [], []
    for key, (kind, val, tr, f) in base.items():
        if kind == 'plurals' and tr and not {'one', 'other'} <= set(val):
            errors.append(f'QUANTITY values/{f} {key}: en plurals need one+other, has {sorted(val)}')
    for loc in locales:
        d = f'values-{loc}'
        if not os.path.isdir(os.path.join(RES, d)):
            errors.append(f'MISSING-DIR {d}')
            continue
        tr_map = load(d)
        for key, (kind, val, tr, f) in base.items():
            if not tr:
                if key in tr_map:
                    errors.append(f'EXTRA {d} {key}: translatable="false" in default')
                continue
            if key not in tr_map:
                errors.append(f'MISSING {d}/{f} {key}')
                continue
            k2, v2, _, f2 = tr_map[key]
            if f2 != f:
                errors.append(f'FILE {d} {key}: in {f2}, default in {f}')
            if k2 != kind:
                errors.append(f'KIND {d} {key}: {k2} vs {kind}')
                continue
            if kind == 'string':
                if placeholders(v2) != placeholders(val):
                    errors.append(f'PLACEHOLDER {d} {key}: {placeholders(v2)} vs {placeholders(val)}')
                pairs = [(val, v2)]
            else:
                if 'other' not in v2:
                    errors.append(f'QUANTITY {d} {key}: missing "other"')
                ref = placeholders(val.get('other', ''))
                for q, t in v2.items():
                    if placeholders(t) != ref:
                        errors.append(f'PLACEHOLDER {d} {key}[{q}]: {placeholders(t)} vs {ref}')
                pairs = [(val.get('other', ''), v2.get('other', ''))]
            for en, other in pairs:
                words = set(re.findall(r'[A-Za-z]{3,}', en)) - BRANDS
                if en == other and words:
                    msg = f'UNTRANSLATED? {d} {key}: "{en[:60]}"'
                    (errors if strict else warnings).append(msg)
        for key in tr_map:
            if key not in base:
                errors.append(f'EXTRA {d} {key}: not in default')
    for w in warnings:
        print('warn:', w)
    for e in errors:
        print('ERROR:', e)
    keys = sum(1 for v in base.values() if v[2])
    print(f'== l10n: {keys} translatable keys, locales {",".join(locales)}: {len(errors)} errors, {len(warnings)} warnings')
    return 1 if errors else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
