import os
import re

jp = 'src/main/java/cc/vulpfm/app/MainActivity.java'
src = open(jp, encoding='utf-8').read()


def block_bounds(text, needle):
    start = text.index(needle)
    i = text.index('{', start)
    depth = 0
    end = None
    for j in range(i, len(text)):
        ch = text[j]
        if ch == '{':
            depth += 1
        elif ch == '}':
            depth -= 1
            if depth == 0:
                end = j + 1
                break
    return start, end


def rep(old, new, s):
    if old not in s:
        raise SystemExit('MISSING: ' + old[:100])
    return s.replace(old, new, 1)

# ---- A) showTokenDialogUnsafe ----
s1, e1 = block_bounds(src, 'private void showTokenDialogUnsafe(final int brand) {')
block = src[s1:e1]
block = rep('        final boolean anis = brand == BRAND_ANIS;\n', '        final boolean anis = brand == BRAND_ANIS;\n        final int brandA = anis ? ANIS_BLUE_DEEP : ORANGE;\n        final int brandB = anis ? ANIS_BLUE : ORANGE2;\n', block)
block = rep('        root.setBackground(borderBox(LINE, CARD, 1, 16));', '        root.setBackground(borderBox(brandA, CARD, 2, 16));', block)
block = rep('        root.addView(title, new LinearLayout.LayoutParams(-1, -2));', '        title.setTextColor(brandA);\n        root.addView(title, new LinearLayout.LayoutParams(-1, -2));', block)
block = rep('final TextView fetch = anis ? actionLabelBlue(Lang.t(this, "getToken")) : actionLabel(Lang.t(this, "getToken"));', 'final TextView fetch = tv(Lang.t(this, "getToken"), WHITE, 12f, true); styleTokenBtn(fetch, brandA, brandB);', block)
block = rep('final TextView positive = anis ? actionLabelBlue(Lang.t(this, "tokenActivate")) : actionLabel(Lang.t(this, "tokenActivate"));', 'final TextView positive = tv(Lang.t(this, "tokenActivate"), WHITE, 12f, true); styleTokenBtn(positive, brandA, brandB);', block)
block = rep('final TextView negative = tv(Lang.t(this, "cancel"), DIM, 13, true);', 'final TextView negative = tv(Lang.t(this, "cancel"), DIM, 12, true);', block)
block = rep('        negative.setPadding(dp(12), dp(6), dp(12), dp(6));\n', '        negative.setPadding(dp(4), dp(4), dp(4), dp(4));\n        negative.setSingleLine(true);\n        negative.setMaxLines(1);\n        negative.setGravity(Gravity.CENTER);\n        negative.setIncludeFontPadding(false);\n        if (Build.VERSION.SDK_INT >= 26) negative.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);\n', block)
block = block.replace('        negative.setMinHeight(dp(40));\n', '        negative.setMinHeight(dp(44));\n')
block = rep('LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, dp(42), 1f);', 'LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, dp(44), 1.35f);', block)
block = rep('bp1.setMargins(dp(2), dp(10), dp(2), 0);', 'bp1.setMargins(dp(3), dp(10), dp(3), 0);', block)
block = rep('LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(42), 1f);', 'LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(44), 0.9f);', block)
block = rep('bp2.setMargins(dp(2), dp(10), dp(2), 0);', 'bp2.setMargins(dp(3), dp(10), dp(3), 0);', block)
block = rep('LinearLayout.LayoutParams bp3 = new LinearLayout.LayoutParams(0, dp(42), 1f);', 'LinearLayout.LayoutParams bp3 = new LinearLayout.LayoutParams(0, dp(44), 1.35f);', block)
block = rep('bp3.setMargins(dp(2), dp(10), dp(2), 0);', 'bp3.setMargins(dp(3), dp(10), dp(3), 0);', block)
src = src[:s1] + block + src[e1:]

# ---- B) showGetTokenDialog ----
s2, e2 = block_bounds(src, 'private void showGetTokenDialog(final int brand) {')
block = src[s2:e2]
block = rep('            boolean anis = brand == BRAND_ANIS;\n', '            boolean anis = brand == BRAND_ANIS;\n            int brandA = anis ? ANIS_BLUE_DEEP : ORANGE;\n            int brandB = anis ? ANIS_BLUE : ORANGE2;\n', block)
block = rep('            root.setBackground(borderBox(LINE, CARD, 1, 16));', '            root.setBackground(box(CARD, 24));', block)
block = rep('            TextView close = anis ? actionLabelBlue(Lang.t(this, "close")) : actionLabel(Lang.t(this, "close"));', '            TextView close = tv(Lang.t(this, "close"), WHITE, 13f, true);\n            styleTokenBtn(close, brandA, brandB);', block)
block = rep('            dialog.show();\n', '            dialog.show();\n            try {\n                android.view.Window dw = dialog.getWindow();\n                if (dw != null) {\n                    dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));\n                    dw.setDimAmount(0.65f);\n                    android.view.WindowManager.LayoutParams wlp = dw.getAttributes();\n                    wlp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;\n                    dw.setAttributes(wlp);\n                }\n            } catch (Throwable ignored) { }\n', block)
src = src[:s2] + block + src[e2:]
src = rep('        box.setBackground(borderBox(color, isDark ? 0xFF101820 : 0xFFFFFFFF, 1, 16));', '        box.setBackground(box(isDark ? 0xFF141A22 : 0xFFFFFFFF, 18));', src)

helper_anchor = '    private void showTokenDialog() { showTokenDialog(BRAND_FOX); }\n'
helper_lines = [
    '    private void showTokenDialog() { showTokenDialog(BRAND_FOX); }',
    '',
    '    /** Fox/Anis token buttons: clean white text on the brand colour, fitted on one line. */',
    '    private void styleTokenBtn(TextView btn, int c1, int c2) {',
    '        try {',
    '            btn.setTextColor(android.graphics.Color.WHITE);',
    '            btn.setSingleLine(true);',
    '            btn.setMaxLines(1);',
    '            btn.setGravity(Gravity.CENTER);',
    '            btn.setIncludeFontPadding(false);',
    '            btn.setPadding(dp(4), dp(4), dp(4), dp(4));',
    '            btn.setMinHeight(dp(44));',
    '            btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);',
    '            if (Build.VERSION.SDK_INT >= 26) {',
    '                btn.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);',
    '            }',
    '            btn.setBackground(gradientBox(c1, c2, 12));',
    '        } catch (Throwable t) { logCrash(t); }',
    '    }',
]
src = rep(helper_anchor, '\n'.join(helper_lines) + '\n', src)
open(jp, 'w', encoding='utf-8').write(src)
print('JAVA_OK')

# ---- C) MangoTab move buttons ----
mp = 'src/main/java/cc/vulpfm/app/MangoTab.java'
mt = open(mp, encoding='utf-8').read()
mt = rep('for (final MangoClient.AudioItem item : audios) {', 'for (int idx = 0; idx < audios.size(); idx++) {\n            final int pos = idx;\n            final MangoClient.AudioItem item = audios.get(idx);', mt)
del_line = '                TextView del = pill('
di = mt.index(del_line)
arrows = '                TextView up = pill("\u25b2", cText());\n                up.setEnabled(pos > 0);\n                up.setAlpha(pos > 0 ? 1f : 0.35f);\n                up.setOnClickListener(v -> moveAudio(pos, -1));\n                row.addView(up);\n                TextView down = pill("\u25bc", cText());\n                down.setEnabled(pos < audios.size() - 1);\n                down.setAlpha(pos < audios.size() - 1 ? 1f : 0.35f);\n                down.setOnClickListener(v -> moveAudio(pos, 1));\n                row.addView(down);\n'
mt = mt[:di] + arrows + mt[di:]
anchor2 = '    private void loadAudios() {'
move_lines = [
    '    private void moveAudio(final int pos, final int dir) {',
    '        if (currentDevice == null || token == null || token.isEmpty()) return;',
    '        final int target = pos + dir;',
    '        if (pos < 0 || target < 0 || target >= audios.size()) return;',
    '        final MangoClient.AudioItem a = audios.get(pos);',
    '        final MangoClient.AudioItem b = audios.get(target);',
    '        if (a.id == null || a.id.isEmpty() || b.id == null || b.id.isEmpty()) return;',
    '        final String sn = currentDevice.stbId;',
    '        final String sa = a.showNo == null || a.showNo.isEmpty() ? String.valueOf(pos + 1) : a.showNo;',
    '        final String sb = b.showNo == null || b.showNo.isEmpty() ? String.valueOf(target + 1) : b.showNo;',
    '        io.execute(() -> {',
    '            try {',
    '                MangoClient.sortAudio(token, a.id, sb, b.id, sa);',
    '                main.post(() -> {',
    '                    try {',
    '                        if (target < audios.size() && pos < audios.size()) java.util.Collections.swap(audios, pos, target);',
    '                        render();',
    '                        loadAudios();',
    '                    } catch (Throwable t) { }',
    '                });',
    '            } catch (Exception e) {',
    '                main.post(() -> {',
    '                    if (handleSessionExpired(e)) return;',
    '                    toast(s("Could not save the order", "Could not save the order"));',
    '                });',
    '            }',
    '        });',
    '    }',
    '',
]
mt = rep(anchor2, '\n'.join(move_lines) + anchor2, mt)
open(mp, 'w', encoding='utf-8').write(mt)
print('MANGO_OK')

# ---- D) satair_web Mega Share + Fox orange theme ----
MEGA_OLD = r'"\u0645\u0634\u0641\u0631 (".concat(e.encryption||"",")")'
MEGA_NEW = r'"\u0645\u0634\u0641\u0631"'
PALETTE = {
    '#3b82f6': '#ff6a00', '#2563eb': '#e85d00', '#1d4ed8': '#c94e00', '#60a5fa': '#ff8a33',
    '#93c5fd': '#ffb27a', '#bfdbfe': '#ffd6b8', '#dbeafe': '#ffe8d6', '#eff6ff': '#fff4ea',
    '#1e40af': '#8f3a00', '#1e3a8a': '#5e2600',
    '#8b5cf6': '#ff7a00', '#a78bfa': '#ff9a3d', '#c4b5fd': '#ffc08a', '#818cf8': '#ffa15c',
    '#6d28d9': '#b84d00', '#6366f1': '#ff7a00', '#a5b4fc': '#ffc7a1', '#d8b4fe': '#ffd2ad',
    '#c7d2fe': '#ffe0c7', '#9333ea': '#cc5200', '#7c3aed': '#b54800', '#a855f7': '#ff7a00',
    '#c084fc': '#ffa64d',
    '#030712': '#0b0b0f', '#0f172a': '#0f0f13', '#111827': '#15151a', '#1e293b': '#1d1d24',
    '#1f2937': '#22222a', '#334155': '#33333d', '#374151': '#3a3a44', '#475569': '#4a4a55',
    '#eef2f6': '#fff6ec', '#f1f5f9': '#fff8f0', '#f8fafc': '#fffaf4', '#e2e8f0': '#f0e4d8',
    '#cbd5e1': '#d8c8b8', '#d1d5db': '#caa98f', '#e5e7eb': '#e8dccf', '#9ca3af': '#a89684',
    '#6b7280': '#7c6a5c', '#4b5563': '#4a4140',
}
RGB_MAP = [
    ('59 130 246', '255 106 0'), ('37 99 235', '232 93 0'), ('29 78 216', '201 78 0'),
    ('96 165 250', '255 138 51'), ('147 197 253', '255 178 122'), ('191 219 254', '255 214 184'),
    ('219 234 254', '255 232 214'), ('239 246 255', '255 244 234'), ('30 64 175', '143 58 0'),
    ('30 58 138', '94 38 0'), ('3 7 18', '11 11 15'), ('15 23 42', '15 15 19'),
    ('17 24 39', '21 21 26'), ('30 41 59', '29 29 36'), ('31 41 55', '34 34 42'),
    ('51 65 85', '51 51 61'), ('55 65 81', '58 58 68'), ('71 85 105', '74 74 85'),
    ('238 242 246', '255 246 236'), ('241 245 249', '255 248 240'), ('248 250 252', '255 250 244'),
    ('226 232 240', '240 228 216'), ('203 213 225', '216 200 184'),
]
HEX_RE = re.compile(r'#([0-9a-fA-F]{6})([0-9a-fA-F]{2})?\b')


def map_hex(m):
    base = '#' + m.group(1).lower()
    r = PALETTE.get(base)
    if not r:
        return m.group(0)
    return r + (m.group(2) or '')


base_dir = 'src/main/assets/satair_web'
mega_total = 0
changed = []
for dp, dn, fn in os.walk(base_dir):
    for f in fn:
        p = os.path.join(dp, f)
        ext = os.path.splitext(f)[1].lower()
        if ext not in ('.css', '.js', '.html'):
            continue
        t = open(p, encoding='utf-8').read()
        orig = t
        if ext == '.js' and f.startswith('main.'):
            n = t.count(MEGA_OLD)
            if n:
                t = t.replace(MEGA_OLD, MEGA_NEW)
                mega_total += n
        t = HEX_RE.sub(map_hex, t)
        for a, b in RGB_MAP:
            t = t.replace(a, b)
        if f == 'index.html' and 'name="theme-color"' not in t:
            t = t.replace('<meta charset="UTF-8"/>', '<meta charset="UTF-8"/><meta name="theme-color" content="#0B0B0F"/>')
        if f.startswith('main.') and f.endswith('.css') and '/* FoX FM orange theme */' not in t:
            ov = [
                '',
                '/* FoX FM orange theme */',
                ':root{--fox:#FF6A00;--fox2:#FF7A00;--fox-dark:#0B0B0F;--fox-card:#15151A;--fox-line:#2B2B34;--fox-light:#FFF6EC;}',
                'body{background:#0B0B0F}',
                'html[data-theme=light],html[data-theme=light] body{background:#FFF6EC!important;color:#1A1310!important}',
                'html[data-theme=light] .bg-gray-950,html[data-theme=light] .bg-gray-900,html[data-theme=light] .bg-slate-900,html[data-theme=light] .bg-slate-950{background-color:#FFFFFF!important}',
                'html[data-theme=light] .border-gray-800,html[data-theme=light] .border-gray-700,html[data-theme=light] .border-slate-800{border-color:#EADBCB!important}',
                'html[data-theme=light] .text-gray-400,html[data-theme=light] .text-slate-400{color:#7A6252!important}',
                '::selection{background:#FF6A00;color:#fff}',
                '',
            ]
            t = t + '\n'.join(ov)
        if t != orig:
            open(p, 'w', encoding='utf-8').write(t)
            changed.append(p)
print('MEGA_SHARE_REPLACED', mega_total)
print('WEB_FILES_CHANGED', len(changed))

left = 0
for dp, dn, fn in os.walk('.'):
    if '.git' in dp:
        continue
    for f in fn:
        if f == 'src.tar.gz' or f.startswith('apply_1616') or f.startswith('apply-fixes'):
            continue
        ext = os.path.splitext(f)[1].lower()
        if ext in ('.png', '.jpg', '.webp', '.apk', '.gz', '.zip'):
            continue
        p = os.path.join(dp, f)
        try:
            t = open(p, encoding='utf-8', errors='replace').read()
        except Exception:
            continue
        left += len(re.findall(r'mega\s*share', t, re.I))
print('MEGA_SHARE_LEFT', left)

# ---- E) upload-catalog workflow ----
wf_lines = [
    'name: Upload radio catalog to R2 (foxfm/catalog.json)',
    '',
    'on:',
    '  workflow_dispatch:',
    '  push:',
    '    paths:',
    '      - "src/main/assets/radio-catalog.json"',
    '',
    'permissions:',
    '  contents: read',
    '',
    'env:',
    '  AWS_ACCESS_KEY_ID: eaa854a2809098f24eee785f93d6d143',
    '  AWS_SECRET_ACCESS_KEY: ee3859eb973b40662a9a7c249d737728f3975977fbc23f5573201a401e651093',
    '  AWS_DEFAULT_REGION: auto',
    '  ENDPOINT: https://65ace9049c078671602efa0f3a2d573e.r2.cloudflarestorage.com',
    '  B: s3://foxfm',
    '  PUB: https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev',
    '',
    'jobs:',
    '  upload:',
    '    runs-on: ubuntu-latest',
    '    timeout-minutes: 10',
    '    steps:',
    '      - uses: actions/checkout@v4',
    '      - name: Upload catalog.json to foxfm bucket',
    '        run: |',
    '          set -euo pipefail',
    '          cp src/main/assets/radio-catalog.json /tmp/catalog.json',
    '          SIZE=$(wc -c < /tmp/catalog.json)',
    '          echo "LOCAL_BYTES=$SIZE"',
    '          aws --endpoint-url "$ENDPOINT" s3 cp /tmp/catalog.json "$B/catalog.json" --content-type "application/json" --cache-control "public, max-age=300" --only-show-errors',
    '          curl -fsS "$PUB/catalog.json" -o /tmp/probe.json',
    '          cmp /tmp/catalog.json /tmp/probe.json',
    '          echo "R2_CATALOG_OK bytes=$SIZE"',
]
open('.github/workflows/upload-catalog.yml', 'w', encoding='utf-8').write('\n'.join(wf_lines) + '\n')

for w in [
    '.github/workflows/inspect-satair.yml',
    '.github/workflows/inspect-mango.yml',
    '.github/workflows/apply-fixes.yml',
    'scripts/apply_1616_fixes.py',
]:
    if os.path.exists(w):
        os.remove(w)
print('APPLY_DONE')
