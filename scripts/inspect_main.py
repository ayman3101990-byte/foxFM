import pathlib

lines = pathlib.Path('src/main/java/cc/vulpfm/app/MainActivity.java').read_text(encoding='utf-8').splitlines()

def show(needle, count=120, after=0):
    print('\n=====', needle)
    for i, l in enumerate(lines):
        if needle in l:
            print('line', i + 1)
            for j in range(i + after, min(len(lines), i + after + count)):
                print(f'{j+1}: {lines[j]}')
            return

show('private void showGetTokenDialog', 100)
show('final Dialog confirm = new Dialog(this);', 80, 20)
show('private void beginLinksExport', 100)
show('String linksFileName', 60)
show('EXTRA_TITLE', 20)
