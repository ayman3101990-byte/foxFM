import pathlib

p = pathlib.Path('src/main/java/cc/vulpfm/app/MainActivity.java')
lines = p.read_text(encoding='utf-8').splitlines()
print('TOTAL_LINES', len(lines))

def show(needle, before=2, after=28, max_hits=3):
    hits = [i for i, l in enumerate(lines) if needle in l]
    print('\n===== ', needle, ' hits=', len(hits))
    for i in hits[:max_hits]:
        a = max(0, i - before)
        b = min(len(lines), i + after)
        print('--- line', i + 1)
        for j in range(a, b):
            print(f'{j+1}: {lines[j]}')

for needle in ['showTokenDialog', 'beginLinksExport', 'فتح الملف', 'صوتيات FoX FM', 'تفعيل التوكن', 'ادخل توكنك', 'قناة ', 'المباراة:', 'القنوات الناقلة', 'يعرض أيضاً على', 'مسح الكاش', 'Dialog(', 'new AlertDialog']:
    show(needle)
