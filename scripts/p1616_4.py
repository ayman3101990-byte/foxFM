import pathlib, sys

ROOT = pathlib.Path('.')


def read(p):
    return (ROOT / p).read_text(encoding='utf-8')


def write(p, t):
    (ROOT / p).write_text(t, encoding='utf-8')


def rep(p, old, new, count=1):
    t = read(p)
    if new in t:
        return
    if old not in t:
        print('MISSING', p, repr(old[:120]))
        sys.exit(1)
    write(p, t.replace(old, new, count))


MA = 'src/main/java/cc/vulpfm/app/MainActivity.java'

# ---------------- 7) radio tab: station count beside each section chip ----------------
# Shows e.g. «قرآن · 12» computed from catalog.json (RadioCatalog snapshot).
rep(MA,
    '        for (int k = 0; k < subBtns.length; k++) {\n'
    '            boolean on = k == radioSub;\n'
    '            subBtns[k].setBackground(on ? box(ORANGE, 19) : borderBox(LINE, CARD, 1, 19));\n'
    '            subBtns[k].setTextColor(on ? WHITE : TEXT);\n'
    '        }\n',
    '        for (int k = 0; k < subBtns.length; k++) {\n'
    '            boolean on = k == radioSub;\n'
    '            subBtns[k].setBackground(on ? box(ORANGE, 19) : borderBox(LINE, CARD, 1, 19));\n'
    '            subBtns[k].setTextColor(on ? WHITE : TEXT);\n'
    '            // 1.6.16: station count beside each section, computed from catalog.json\n'
    '            String label = Lang.t(this, RADIO_SUB_KEYS[k]);\n'
    '            int count = catalog == null ? 0 : catalog.current().category(k).size();\n'
    '            subBtns[k].setText(count > 0 ? label + " · " + count : label);\n'
    '        }\n')

rep(MA,
    '    private void fillRadioList() {\n'
    '        if (radioList == null) return;\n'
    '        radioList.removeAllViews();\n',
    '    private void fillRadioList() {\n'
    '        if (radioList == null) return;\n'
    '        styleRadioSubs(); // 1.6.16: keep the section station counts current\n'
    '        radioList.removeAllViews();\n')

print('1.6.16 part 4 applied')
