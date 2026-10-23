"""Play store graphics: the 512 x 512 hi-res icon and a 1024 x 500 feature graphic per listing locale.

    python tools/store/build_graphics.py [out_dir]      (default: build/store, git-ignored)

Drawn as HTML/SVG and rasterized with headless Chrome. The glyph is the launcher icon
(app/src/main/res/drawable/ic_launcher_foreground.xml, 108-unit canvas) on #3F51B5. Taglines say "short videos"
generically: no YouTube / Instagram / TikTok marks in graphics (closed_testing.md §3).
"""
import os
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
CHROME = os.environ.get('CHROME', r'C:\Program Files\Google\Chrome\Application\chrome.exe')

# The launcher foreground, verbatim from ic_launcher_foreground.xml.
GLYPH = """
<path d="M54,35A19,19 0,1 1,54 73A19,19 0,1 1,54 35Z" fill="none" stroke="#fff" stroke-width="4"/>
<path d="M54,25.5L54,39M54,69L54,82.5M25.5,54L39,54M69,54L82.5,54" stroke="#fff" stroke-width="4"
  stroke-linecap="round"/>
<path fill="#fff" d="M61.9,52.5Q64.5,54 61.9,55.5L51.35,61.59Q48.75,63.09 48.75,60.09L48.75,47.91Q48.75,44.91
  51.35,46.41Z"/>
"""

LOCALES = {  # code -> (html lang, font stack, tagline)
    'ko': ('ko', '"Malgun Gothic"', '숏폼을 보면 사이렌이 울려요.<br>끄려면 걸으세요.'),
    'en': ('en', '"Segoe UI"', 'Short videos set off a siren.<br>Walk to stop it.'),
    'ja': ('ja', '"Yu Gothic UI", "Meiryo"', 'ショート動画を見るとサイレン。<br>止めるには歩こう。'),
    'zh-Hans': ('zh-Hans', '"Microsoft YaHei"', '看短视频就响警报，<br>走路才能关掉。'),
    'zh-Hant': ('zh-Hant', '"Microsoft JhengHei"', '看短影音就響警報，<br>走路才能關掉。'),
}

ICON = f"""<!doctype html><html><head><meta charset="utf-8"><style>
html,body{{margin:0;width:512px;height:512px;overflow:hidden;background:#3F51B5}}</style></head><body>
<svg width="512" height="512" viewBox="0 0 108 108"><rect width="108" height="108" fill="#3F51B5"/>{GLYPH}</svg>
</body></html>"""

FEATURE = """<!doctype html><html lang="{lang}"><head><meta charset="utf-8"><style>
html,body{{margin:0;width:1024px;height:500px;overflow:hidden}}
body{{background:radial-gradient(circle at 78% 30%,#5c6bc0 0,#3f51b5 45%,#283593 100%);font-family:{font},sans-serif;
  color:#fff;display:flex;align-items:center;gap:56px;padding:0 96px;box-sizing:border-box}}
.mark{{flex:none;width:248px;height:248px;border-radius:56px;background:rgba(255,255,255,.12);
  box-shadow:0 0 0 2px rgba(255,255,255,.18) inset;display:flex;align-items:center;justify-content:center}}
.mark svg{{width:212px;height:212px}}  /* glyph incl. crosshair ticks fits the 248 px mark (300 px overflowed) */
h1{{margin:0 0 18px;font:800 64px/1.05 {font},sans-serif;letter-spacing:-1px}}
p{{margin:0;font:600 38px/1.35 {font},sans-serif;color:rgba(255,255,255,.92)}}
.waves{{position:absolute;right:-60px;bottom:-120px;width:520px;height:520px;border-radius:50%;
  box-shadow:0 0 0 40px rgba(255,255,255,.04),0 0 0 100px rgba(255,255,255,.03),0 0 0 170px rgba(255,255,255,.02)}}
</style></head><body><div class="waves"></div>
<div class="mark"><svg viewBox="22 22 64 64">{glyph}</svg></div>
<div><h1>ShortsHunter</h1><p>{tagline}</p></div>
</body></html>"""


def shoot(html, out_png, width, height):
    # --disable-lcd-text: otherwise headless Chrome renders text with LCD subpixel colour fringes.
    with tempfile.TemporaryDirectory() as tmp:
        page = os.path.join(tmp, 'page.html')
        with open(page, 'w', encoding='utf-8') as f:
            f.write(html)
        subprocess.run([CHROME, '--headless=new', '--disable-gpu', '--disable-lcd-text', '--hide-scrollbars', '--no-first-run',
                        f'--user-data-dir={os.path.join(tmp, "profile")}', '--force-device-scale-factor=1',
                        f'--window-size={width},{height}', f'--screenshot={out_png}', 'file:///' + page.replace('\\', '/')],
                       check=True, capture_output=True, timeout=120)
    print(f'{out_png} ({width}x{height})')


def main():
    out = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'build', 'store'))
    os.makedirs(out, exist_ok=True)
    shoot(ICON, os.path.join(out, 'icon_512.png'), 512, 512)
    for code, (lang, font, tagline) in LOCALES.items():
        html = FEATURE.format(lang=lang, font=font, glyph=GLYPH, tagline=tagline)
        shoot(html, os.path.join(out, f'feature_{code}.png'), 1024, 500)


if __name__ == '__main__':
    main()
