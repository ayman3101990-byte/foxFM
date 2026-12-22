import pathlib
import re
import sys

ROOT = pathlib.Path('.')
SRC = ROOT / 'src/main/java/cc/vulpfm/app'

p = SRC / 'MainActivity.java'
t = p.read_text(encoding='utf-8')
old = 'if (Build.VERSION.SDK_INT >= 29) code.setImportantForContentCapture('
new = 'if (Build.VERSION.SDK_INT >= 30) code.setImportantForContentCapture('
if old not in t:
    print('MISSING MainActivity NewApi guard'); sys.exit(1)
p.write_text(t.replace(old, new), encoding='utf-8')
print('patched MainActivity')

for name in ['DelayAudioProcessor', 'PlayerService', 'ProtectedAnisDataSource', 'ProtectedFoxDataSource']:
    f = SRC / (name + '.java')
    t = f.read_text(encoding='utf-8')
    if '@SuppressLint("UnsafeOptInUsageError")' in t:
        print('already', name); continue
    if 'import android.annotation.SuppressLint;' not in t:
        t = t.replace('package cc.vulpfm.app;', 'package cc.vulpfm.app;\n\nimport android.annotation.SuppressLint;', 1)
    lines = t.splitlines()
    idx = None
    for i, l in enumerate(lines):
        if re.search(r'\bclass\s+' + name + r'\b', l):
            idx = i; break
    if idx is None:
        print('MISSING class', name); sys.exit(1)
    lines.insert(idx, '@SuppressLint("UnsafeOptInUsageError")')
    f.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print('patched', name)
