import pathlib

p = pathlib.Path('src/main/java/cc/vulpfm/app/MainActivity.java')
lines = p.read_text(encoding='utf-8').splitlines()

def head(needle, offset=0, count=140, nth=0):
    hits = [i for i, l in enumerate(lines) if needle in l]
    print('\n===== ', needle, 'hits', len(hits))
    if len(hits) <= nth:
        return
    s = max(0, hits[nth] + offset)
    e = min(len(lines), s + count)
    for j in range(s, e):
        print(f'{j+1}: {lines[j]}')

head('private void showTokenDialogUnsafe', 0, 260)
head('private void showTokenDialogFallback', 0, 160)
head('private void fillChannelCards', 0, 120)
head('private java.util.List<SchChannel> channelsOf', 0, 90)
head('List<SchChannel> channelsOf', 0, 90)
head('private void fillSettings', 0, 40)
