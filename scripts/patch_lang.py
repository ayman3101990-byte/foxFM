import re
p = 'src/main/java/cc/vulpfm/app/MainActivity.java'
s = open(p, encoding='utf-8').read()
if "setItem('lang'" in s:
    print('already patched')
else:
    m = re.search(r'void\s+onPageFinished\s*\([^)]*\)\s*\{', s)
    if not m:
        print('needle not found')
    else:
        ins = '''try { String lg = Lang.isEn(MainActivity.this) ? "en" : "ar"; view.evaluateJavascript("(function(){try{localStorage.setItem('lang','" + lg + "');}catch(e){}})()", null); } catch (Throwable tLg) { }'''
        pos = m.end()
        s = s[:pos] + '\n                    ' + ins + s[pos:]
        open(p, 'w', encoding='utf-8').write(s)
        print('patched at', pos)
