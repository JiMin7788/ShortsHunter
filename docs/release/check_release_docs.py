#!/usr/bin/env python3
"""Checks for the v1 localization + release docs (M18 AC3-AC5). Read-only; exit 1 on any finding.

Usage (repo root): python docs/release/check_release_docs.py
  1. overlay  — CJK overlay strings with realistic maximum numbers: title <= 16, body <= 24 chars (05 §3)
  2. glossary — every glossary term (05 §5) counted per locale in the Android strings, the iOS String Catalogs and
                the privacy policy; known conflicting variants and wrong-script characters (zh-Hans vs zh-Hant) reported
  3. listing  — play_listing_draft.md field limits (Play title 30 / short 80 / full 4000; App Store name 30 /
                subtitle 30 / keywords 100 UTF-8 bytes)
  4. disclosure — accessibility_declaration.md §4 equals the resource strings verbatim (5 locales)
"""
import glob
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
DOCS = os.path.join(ROOT, 'docs', 'release')
CJK = [('ko', 'values-ko'), ('ja', 'values-ja'), ('zh-Hans', 'values-b+zh+Hans'), ('zh-Hant', 'values-b+zh+Hant')]
B = chr(92)


def unescape(s):
    """Android string escapes -> displayed text."""
    s = re.sub(re.escape(B) + 'u([0-9A-Fa-f]{4})', lambda m: chr(int(m.group(1), 16)), s)
    return s.replace(B + 'n', '\n').replace(B + "'", "'").replace(B + '"', '"')


def load(d, files='strings*.xml'):
    """{name: text} for <string>, {name: 'other' item} for <plurals>, escapes resolved."""
    out = {}
    for p in sorted(glob.glob(os.path.join(RES, d, files))):
        for el in ET.parse(p).getroot():
            if el.tag == 'string':
                out[el.get('name')] = unescape(''.join(el.itertext()))
            elif el.tag == 'plurals':
                other = [i for i in el.findall('item') if i.get('quantity') == 'other']
                out[el.get('name')] = unescape(''.join(other[0].itertext())) if other else ''
    return out


def check_overlay():
    """Longest overlay strings per locale with the largest realistic numbers (AppSettings ranges)."""
    maxn = {'overlay_warning_body': 30, 'overlay_siren_steps': 1000, 'overlay_emergency': 3,
            'overlay_allowance_body': 120}
    titles = {'overlay_warning_title', 'overlay_siren_title', 'overlay_steps_unavailable_title',
              'overlay_allowance_title', 'overlay_sleep_title'}
    bad = 0
    for loc, d in CJK:
        rows = []
        for k, v in load(d, 'strings_overlay.xml').items():
            v = v.replace('%1$d', str(maxn.get(k, 0)))
            lim = 16 if k in titles else 24
            rows.append((len(v), lim, k, v))
            bad += len(v) > lim
        t = max(r for r in rows if r[2] in titles)
        b = max(r for r in rows if r[2] not in titles)
        print(f'overlay {loc:7s} longest title {t[0]}/16 {t[2]} "{t[3]}" | longest body {b[0]}/24 {b[2]} "{b[3]}"')
        for r in rows:
            if r[0] > r[1]:
                print(f'  OVER {r[0]}/{r[1]} {r[2]}: {r[3]}')
    return bad


# concept: {locale: (term regex, [conflicting variant regexes])}
GLOSSARY = [
    ('Shorts', {'ja': ('ショート(?!動画)', ['ショーツ', 'Shorts(?!Hunter)']), 'zh-Hans': ('Shorts(?!Hunter)', ['短片']), 'zh-Hant': ('Shorts(?!Hunter)', ['短片'])}),
    ('Reels', {'ja': ('リール', ['Reels', 'リールズ']), 'zh-Hans': ('Reels', ['快拍']), 'zh-Hant': ('Reels', ['快拍'])}),
    ('TikTok', {'ja': ('TikTok', ['ティックトック']), 'zh-Hans': ('TikTok（抖音）', ['TikTok(?!（抖音）)']), 'zh-Hant': ('TikTok', ['抖音'])}),
    ('short-form video', {'ja': ('ショート動画', ['短尺動画', 'ショートフォーム', '縦型動画']), 'zh-Hans': ('短视频', ['短影片', '短视讯', '短影音']), 'zh-Hant': ('短影音', ['短視頻', '短影片', '短视频'])}),
    ('short-form session', {'ja': ('ショート動画の視聴', ['セッション']), 'zh-Hans': ('短视频观看', ['会话']), 'zh-Hant': ('短影音觀看', ['工作階段'])}),
    ('warning', {'ja': ('警告', ['ワーニング']), 'zh-Hans': ('警告', ['预警']), 'zh-Hant': ('警告', ['預警'])}),
    ('siren', {'ja': ('サイレン', ['警笛']), 'zh-Hans': ('警报', ['警笛', '汽笛', '报警']), 'zh-Hant': ('警報', ['警笛', '汽笛', '報警'])}),
    ('steps', {'ja': ('歩', ['ステップ']), 'zh-Hans': ('步', ['脚步']), 'zh-Hant': ('步', ['腳步'])}),
    ('steps to unlock', {'ja': ('解除に必要な歩数', ['解除歩数']), 'zh-Hans': ('解锁所需步数', ['解锁步数']), 'zh-Hant': ('解鎖所需步數', ['解鎖步數'])}),
    ('emergency unlock', {'ja': ('緊急解除', ['緊急ロック解除', '緊急アンロック']), 'zh-Hans': ('紧急解锁', ['紧急解除']), 'zh-Hant': ('緊急解鎖', ['緊急解除'])}),
    ('Sleep mode', {'ja': ('おやすみモード', ['睡眠モード', 'スリープモード']), 'zh-Hans': ('睡眠模式', ['就寝模式']), 'zh-Hant': ('睡眠模式', ['就寢模式'])}),
    ('bedtime', {'ja': ('就寝時間', ['就寝時刻', '寝る時間']), 'zh-Hans': ('就寝时间', ['睡觉时间', '就寢']), 'zh-Hant': ('就寢時間', ['睡覺時間', '就寝'])}),
    ('free time', {'ja': ('フリータイム', ['自由時間']), 'zh-Hans': ('自由时间', ['免费时间', '空闲时间']), 'zh-Hant': ('自由時間', ['免費時間', '空閒時間'])}),
    ('resisted', {'ja': ('我慢できた', ['我慢した', '耐えた']), 'zh-Hans': ('忍住了', ['忍住的', '抵制']), 'zh-Hant': ('忍住了', ['忍住的', '抵制'])}),
    ('streak', {'ja': ('連続記録', ['ストリーク', '連続日数']), 'zh-Hans': (r'连续(天数|\d+天|%1\$d天)', ['连续记录', '连胜']), 'zh-Hant': (r'連續(天數|\d+天|%1\$d天)', ['連續紀錄', '連續記錄', '連勝'])}),
    ('watch time', {'ja': ('視聴時間', ['再生時間']), 'zh-Hans': ('观看时长', ['观看时间']), 'zh-Hant': ('觀看時間', ['觀看時長'])}),
    ('Stats', {'ja': ('統計', ['スタッツ']), 'zh-Hans': ('统计', ['统计信息']), 'zh-Hant': ('統計', ['統計資訊'])}),
    ('Settings', {'ja': ('設定', []), 'zh-Hans': ('设置', ['设定']), 'zh-Hant': ('設定', ['設置'])}),
    ('setup', {'ja': ('セットアップ', ['オンボーディング', '初期設定']), 'zh-Hans': ('设置向导', ['新手引导', '引导']), 'zh-Hant': ('設定精靈', ['新手導覽', '設定嚮導'])}),
    ('accessibility service', {'ja': ('ユーザー補助サービス', ['アクセシビリティ']), 'zh-Hans': ('无障碍服务', ['辅助功能', '无障碍功能']), 'zh-Hant': ('無障礙服務', ['協助工具', '無障礙功能'])}),
    ('Physical activity permission', {'ja': ('身体活動の権限', ['身体活動権限', 'アクティビティ認識']), 'zh-Hans': ('身体活动权限', ['体能活动', '活动识别', '身体活动的权限']), 'zh-Hant': ('體能活動權限', ['身體活動', '活動辨識'])}),
    ('battery optimization', {'ja': ('電池の最適化', ['バッテリーの最適化', 'バッテリー最適化']), 'zh-Hans': ('电池优化', ['电池最佳化']), 'zh-Hant': ('電池最佳化', ['電池優化', '電池效能最佳化'])}),
    ('Screen Time (iOS)', {'ja': ('スクリーンタイム', ['スクリーン・タイム']), 'zh-Hans': ('屏幕使用时间', ['屏幕时间']), 'zh-Hant': ('螢幕使用時間', ['螢幕時間'])}),
]
# Characters that exist in only one script: (simplified, traditional) pairs.
PAIRS = ('们們 这這 个個 时時 间間 设設 关關 开開 会會 应應 动動 无無 级級 统統 计計 数數 锁鎖 报報 视視 频頻 觉覺 寝寢 '
         '说說 权權 务務 许許 钟鐘 长長 态態 择擇 为為 经經 过過 选選 余餘 离離 题題 标標 结結 构構 储儲 发發 处處 检檢 '
         '测測 须須 启啟 项項 实實 际際 网網 络絡 连連 续續 图圖 读讀 确確 认認 护護 击擊 执執 响響 钮鈕 页頁 传傳 资資 讯訊').split()


def ios_text(loc):
    """All values of one locale in ios/Resources/*.xcstrings (plural variants included)."""
    out = []
    for p in sorted(glob.glob(os.path.join(ROOT, 'ios', 'Resources', '*.xcstrings'))):
        for e in json.load(open(p, encoding='utf-8'))['strings'].values():
            x = e['localizations'].get(loc, {})
            if 'stringUnit' in x:
                out.append(x['stringUnit']['value'])
            for cases in x.get('variations', {}).values():
                out.extend(c['stringUnit']['value'] for c in cases.values())
    return '\n'.join(out)


def check_glossary():
    bad = 0
    for loc, d in CJK[1:]:
        s, ios = '\n'.join(load(d).values()).replace('\u2060', ''), ios_text(loc)  # word joiners are invisible
        policy = os.path.join(DOCS, f'privacy_policy_{loc}.md')
        doc = open(policy, encoding='utf-8').read() if os.path.exists(policy) else ''
        print(f'glossary {loc} (count in Android strings | iOS catalogs | privacy_policy_{loc}.md)')
        for concept, m in GLOSSARY:
            term, variants = m[loc]
            hits = [(v, len(re.findall(v, s + ios))) for v in variants if re.findall(v, s + ios)]
            bad += bool(hits)
            print(f'  {"OK " if not hits else "VAR"} {concept:29s} {term:24s} {len(re.findall(term, s)):3d} | '
                  f'{len(re.findall(term, ios)):3d} | {len(re.findall(term, doc)):3d}' + (f'  variants: {hits}' if hits else ''))
        wrong = {p[1] for p in PAIRS} if loc == 'zh-Hans' else {p[0] for p in PAIRS} if loc == 'zh-Hant' else set()
        chars = sorted({c for c in s + ios + doc if c in wrong})
        if wrong:
            print(f'  wrong-script characters: {chars or "none"}')
        bad += bool(chars)
    return bad


def check_listing():
    lines = open(os.path.join(DOCS, 'play_listing_draft.md'), encoding='utf-8').read().split('\n')
    bad, section, i = 0, '', 0
    while i < len(lines):
        line = lines[i]
        m = re.match(r'^### (\d\.\d) (.*)', line)
        if m:
            section = f'{m.group(1)} {m.group(2)[:28]}'
        m = re.match(r'^- \*\*(Title|Short description|Name|Subtitle|Keywords)\*\* \(≤ (\d+)( bytes)?\): `([^`]*)`', line)
        if m:
            n = len(m.group(4).encode('utf-8')) if m.group(3) else len(m.group(4))
            bad += n > int(m.group(2))
            print(f'listing {"OK " if n <= int(m.group(2)) else "OVER"} {section:32s} {m.group(1):17s} {n:4d}/{m.group(2)}{m.group(3) or ""}')
        if line.startswith('- **Full description**') or line.startswith('- **Description**'):
            j = next(k for k in range(i + 1, len(lines)) if lines[k].startswith('```text'))
            k = next(k for k in range(j + 1, len(lines)) if lines[k].startswith('```'))
            n = len('\n'.join(lines[j + 1:k]))
            bad += n > 4000
            print(f'listing {"OK " if n <= 4000 else "OVER"} {section:32s} {"Description":17s} {n:4d}/4000')
            i = k
        i += 1
    return bad


DISCLOSURE_KEYS = ['onb_a11y_title', 'onb_a11y_intro', 'onb_a11y_read', 'onb_a11y_why', 'onb_a11y_not_stored',
                   'onb_a11y_no_actions', 'onb_a11y_other_apps', 'onb_a11y_debug_dump', 'onb_a11y_consent_hint',
                   'onb_a11y_consent_button', 'onb_prev', 'onb_a11y_status', 'onb_status_on', 'onb_status_off',
                   'onb_a11y_need_enable', 'a11y_service_label', 'a11y_service_description']


def check_disclosure():
    doc = open(os.path.join(DOCS, 'accessibility_declaration.md'), encoding='utf-8').read()
    body = re.search(r'<!-- DISCLOSURE:BEGIN -->\n(.*?)<!-- DISCLOSURE:END -->', doc, re.S).group(1)
    bad = n = 0
    for i, d in enumerate(['values'] + [d for _, d in CJK], 1):
        block = re.search(rf'### 4\.{i} .*?\(`{re.escape(d)}/`\)\n\n```text\n(.*?)\n```', body, re.S).group(1)
        got, cur = {}, None
        for line in block.split('\n'):
            km = re.match(r'^\[(\w+)\]', line)
            if km:
                cur = km.group(1)
                got[cur] = []
            else:
                got[cur].append(line)
        got = {k: '\n'.join(v).rstrip('\n') for k, v in got.items()}
        res = load(d)
        for k in DISCLOSURE_KEYS:
            n += 1
            if got.get(k) != res[k]:
                bad += 1
                print(f'disclosure MISMATCH {d} {k}')
    print(f'disclosure: {n} strings compared (5 locales), {bad} mismatches')
    return bad


if __name__ == '__main__':
    total = check_overlay() + check_glossary() + check_listing() + check_disclosure()
    print(f'== release docs check: {total} findings')
    sys.exit(1 if total else 0)
