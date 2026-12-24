p = 'src/main/java/cc/vulpfm/app/MainActivity.java'
s = open(p, encoding='utf-8').read()
i = s.find('wantLang')
open('scripts/_diag.txt', 'w', encoding='utf-8').write(s[i-100:i+900])
