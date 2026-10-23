"""Builds the public policy site (GitHub Pages) from docs/release/privacy_policy_<lang>.md.

    python tools/site/build_site.py <out_dir>

Needs the `markdown` package (`python -m pip install --user markdown`); run it with plain `python` — `python -I`
hides user site-packages and the import fails.

Values for the placeholders come from tools/site/site.json. Draft-only text is dropped: the leading "> Draft ..."
blockquote, `<VERIFY...>` markers and the "(must match the store listing name)" note after the developer name.
Fails if any `<UPPER_CASE>` placeholder survives. Writes <out_dir>/index.html, <out_dir>/privacy/<lang>/index.html
and .nojekyll; files of the out dir that it does not write (README, .git, app-ads.txt) are left alone.
"""
import html
import json
import os
import re
import sys

import markdown

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
RELEASE = os.path.join(ROOT, 'docs', 'release')

LANGS = {  # code -> (html lang, label, translation note or None)
    'ko': ('ko', '한국어', None),
    'en': ('en', 'English', 'This is a translation. The Korean version is the authoritative text.'),
    'ja': ('ja', '日本語', 'これは翻訳です。韓国語版が正式な文書です。'),
    'zh-Hans': ('zh-Hans', '简体中文', '本文为译文，以韩语版为准。'),
    'zh-Hant': ('zh-Hant', '繁體中文', '本文為譯文，以韓語版為準。'),
}

CSS = """
:root { --bg: #ffffff; --fg: #1b1b1f; --muted: #5d5e66; --accent: #3f51b5; --line: #e2e2ea; --code: #f3f3f8; }
@media (prefers-color-scheme: dark) {
  :root { --bg: #121318; --fg: #e4e1e9; --muted: #a9a9b4; --accent: #b9c3ff; --line: #2e3038; --code: #1e1f26; }
}
* { box-sizing: border-box; }
body { margin: 0; background: var(--bg); color: var(--fg);
  font: 16px/1.65 system-ui, -apple-system, "Segoe UI", Roboto, "Noto Sans KR", "Noto Sans JP", "Noto Sans SC",
  "Noto Sans TC", sans-serif; }
main { max-width: 760px; margin: 0 auto; padding: 24px 16px 64px; }
nav { display: flex; flex-wrap: wrap; gap: 4px 14px; font-size: 14px; padding-bottom: 12px;
  border-bottom: 1px solid var(--line); }
nav a { color: var(--muted); text-decoration: none; } nav a[aria-current] { color: var(--accent); font-weight: 600; }
a { color: var(--accent); overflow-wrap: anywhere; }
h1 { font-size: 1.75rem; line-height: 1.3; margin: 24px 0 8px; }
h2 { font-size: 1.2rem; margin: 32px 0 8px; padding-top: 8px; border-top: 1px solid var(--line); }
code { background: var(--code); padding: 1px 5px; border-radius: 4px; font-size: .9em; overflow-wrap: anywhere; }
.table { overflow-x: auto; margin: 12px 0; }
table { border-collapse: collapse; width: 100%; font-size: 14px; }
th, td { border: 1px solid var(--line); padding: 8px; text-align: left; vertical-align: top; }
th { background: var(--code); }
.note { color: var(--muted); font-size: 14px; margin: 12px 0 0; }
ul.langs { list-style: none; padding: 0; } ul.langs li { margin: 8px 0; }
"""

PAGE = """<!doctype html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title>
<style>{css}</style>
</head>
<body>
<main>
{nav}
{body}
</main>
</body>
</html>
"""


def nav(current, prefix):
    links = []
    for code, (_, label, _) in LANGS.items():
        cur = ' aria-current="page"' if code == current else ''
        links.append(f'<a href="{prefix}{code}/"{cur}>{label}</a>')
    return '<nav>' + ''.join(links) + '</nav>'


def clean(text, cfg):
    lines = text.split('\n')
    # Drop the draft blockquote that follows the title.
    out, in_draft = [], False
    for i, line in enumerate(lines):
        if line.startswith('> ') and all(l.startswith('#') or not l.strip() or l.startswith('> ') for l in lines[:i]):
            in_draft = True
            continue
        if in_draft and not line.strip():
            in_draft = False
        out.append(line)
    text = '\n'.join(out)
    text = re.sub(r'\s*`<VERIFY[^`]*>`', '', text)
    text = re.sub(r'`<DEVELOPER_NAME>`[ \t]*[(（][^)）\n]*[)）]', '`<DEVELOPER_NAME>`', text)
    email = cfg['contact_email']
    text = text.replace('`<DEVELOPER_NAME>`', cfg['developer_name'])
    text = text.replace('`<CONTACT_EMAIL>`', f'[{email}](mailto:{email})')
    text = text.replace('`<EFFECTIVE_DATE>`', cfg['effective_date'])
    left = re.findall(r'<[A-Z][A-Z_]{2,}[^>]*>', text)
    if left:
        sys.exit(f'unfilled placeholders: {sorted(set(left))}')
    # Bare URLs → links (markdown does not autolink them). ASCII URL characters only, so CJK text right after a URL
    # (e.g. a fullwidth parenthesis) stays outside the link.
    return re.sub(r'(?<![(<\[])(https?://[A-Za-z0-9._~:/?#@!$&*+;=%-]*[A-Za-z0-9/#=_-])', r'<\1>', text)


def render(md):
    body = markdown.markdown(md, extensions=['tables', 'sane_lists'])
    return body.replace('<table>', '<div class="table"><table>').replace('</table>', '</table></div>')


def write(path, content):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(content)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = sys.argv[1]
    cfg = json.load(open(os.path.join(os.path.dirname(__file__), 'site.json'), encoding='utf-8'))
    for code, (lang, _, note) in LANGS.items():
        src = open(os.path.join(RELEASE, f'privacy_policy_{code}.md'), encoding='utf-8').read()
        md = clean(src, cfg)
        title = md.split('\n', 1)[0].lstrip('# ').strip()
        body = render(md)
        if note:
            body = body.replace('</h1>', f'</h1>\n<p class="note">{html.escape(note)} '
                                         f'<a href="../ko/">한국어</a></p>', 1)
        write(os.path.join(out, 'privacy', code, 'index.html'),
              PAGE.format(lang=lang, title=html.escape(title), css=CSS, nav=nav(code, '../'), body=body))
    items = ''.join(f'<li><a href="privacy/{c}/">{label}</a></li>' for c, (_, label, _) in LANGS.items())
    index = ('<h1>ShortsHunter</h1>\n<p>Privacy policy · 개인정보처리방침 · プライバシーポリシー · 隐私政策 · 隱私權政策</p>\n'
             f'<ul class="langs">{items}</ul>\n<p class="note">{html.escape(cfg["developer_name"])} · '
             f'<a href="mailto:{cfg["contact_email"]}">{cfg["contact_email"]}</a></p>')
    write(os.path.join(out, 'index.html'), PAGE.format(lang='ko', title='ShortsHunter', css=CSS, nav='', body=index))
    write(os.path.join(out, '.nojekyll'), '')
    print(f'site written to {out}: index + {len(LANGS)} policies')


if __name__ == '__main__':
    main()
