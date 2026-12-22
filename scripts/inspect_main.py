import pathlib

lines = pathlib.Path('src/main/java/cc/vulpfm/app/MainActivity.java').read_text(encoding='utf-8').splitlines()
print('\n'.join(f'{j+1}: {lines[j]}' for j in range(4471, 4560)))
print('\n===== channelsOf')
for i, l in enumerate(lines):
    if 'channelsOf(' in l and ('private' in l or 'static' in l):
        print('\n'.join(f'{j+1}: {lines[j]}' for j in range(i, min(len(lines), i + 80))))
        break
