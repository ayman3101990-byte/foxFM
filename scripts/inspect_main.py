import pathlib
lines = pathlib.Path('src/main/java/cc/vulpfm/app/MainActivity.java').read_text(encoding='utf-8').splitlines()
for a, b in [(5838, 5868), (6318, 6395), (5648, 5700)]:
    print('=====', a, b)
    for j in range(a - 1, min(len(lines), b)):
        print(f'{j+1}: {lines[j]}')
