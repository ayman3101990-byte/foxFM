import re
import sys

# usage: find_tab.py <ui.xml> <label1> [label2 ...]
if len(sys.argv) < 3:
    raise SystemExit(0)
path = sys.argv[1]
labels = sys.argv[2:]
try:
    text = open(path, encoding='utf-8', errors='ignore').read()
except OSError:
    raise SystemExit(0)

for m in re.finditer(r'<node[^>]*>', text):
    node = m.group(0)
    if not any(lbl in node for lbl in labels):
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    if not b:
        continue
    x1, y1, x2, y2 = map(int, b.groups())
    print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
    break
