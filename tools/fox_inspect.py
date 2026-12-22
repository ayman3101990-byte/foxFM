txt = open('src/main/assets/satair_web/static/js/main.8230c3b6.js', encoding='utf-8', errors='replace').read()
i = txt.find('data-st')
print('data-st at', i)
print(txt[max(0, i - 6000):i + 12000])
