#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Fox FM repo maintenance patch tool, run inside GitHub Actions."""
import os, re, sys, glob, json, subprocess

ROOT = os.getcwd()
JAVA = 'src/main/java/cc/vulpfm/app/MainActivity.java'


def read(p):
    with open(p, 'r', encoding='utf-8', errors='replace') as f:
        return f.read()


def write(p, s):
    os.makedirs(os.path.dirname(p), exist_ok=True) if os.path.dirname(p) else None
    with open(p, 'w', encoding='utf-8', newline='\n') as f:
        f.write(s)


def lines_of(p):
    return read(p).split('\n')


def dump_range(out, lines, a, b, label=''):
    out.append('----- LINES %d-%d %s -----' % (a, b, label))
    for i in range(max(1, a), min(len(lines), b) + 1):
        out.append('%4d| %s' % (i, lines[i - 1]))


def task_inspect2(out):
    ls = lines_of(JAVA)
    out.append('MainActivity lines=%d' % len(ls))
    out.append('== svc calls ==')
    for i, l in enumerate(ls):
        if 'svc.' in l or 'playRadio(' in l:
            out.append('%4d| %s' % (i + 1, l.strip()[:200]))
    ranges = [(195, 230, 'delays'), (340, 380, 'sleep'), (400, 480, 'postDelayed'),
              (540, 580, 'selectTab'), (690, 850, 'timeouts'),
              (2055, 2100, 'playFoxChannel area'), (2778, 2930, 'radios'),
              (3335, 3460, 'webview'), (4340, 4400, 'mediaplayer')]
    for a, b, label in ranges:
        dump_range(out, ls, a, b, label)
    out.append('== onState / refreshAll defs ==')
    for i, l in enumerate(ls):
        if re.search(r'(void onState|void refreshAll|void refreshAll\(|onState\()', l):
            out.append('%4d| %s' % (i + 1, l.strip()[:200]))


def main():
    task = sys.argv[1] if len(sys.argv) > 1 else 'inspect2'
    out = []
    if task == 'inspect2':
        task_inspect2(out)
    else:
        out.append('unknown task: %s' % task)
    report = '\n'.join(out)
    os.makedirs('tmp', exist_ok=True)
    with open('tmp/fox-inspect.txt', 'w', encoding='utf-8') as f:
        f.write(report)
    print(report[:60000])


if __name__ == '__main__':
    main()
