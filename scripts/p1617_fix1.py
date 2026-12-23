import pathlib, sys

p = pathlib.Path('src/main/java/cc/vulpfm/app/MangoTab.java')
t = p.read_text(encoding='utf-8')
old = '        Button save = primaryButton('
new = '        TextView save = primaryButton('
if new in t:
    print('already fixed')
    sys.exit(0)
if old not in t:
    print('MISSING MangoTab Button save')
    sys.exit(1)
p.write_text(t.replace(old, new, 1), encoding='utf-8')
print('MangoTab fixed')
