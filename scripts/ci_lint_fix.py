import os
p = 'src/main/java/cc/vulpfm/app/MainActivity.java'
if not os.path.exists(p):
    p = 'app/src/main/java/cc/vulpfm/app/MainActivity.java'
s = open(p, encoding='utf-8').read()
needle = 'String want = isDark ? "dark" : "light";'
if "setItem('lang'" not in s and needle in s:
    ins = '''String lg = Lang.isEn(MainActivity.this) ? "en" : "ar";
                    view.evaluateJavascript("(function(){try{localStorage.setItem('lang','" + lg + "');}catch(e){}})()", null);
                    '''
    s = s.replace(needle, ins + needle, 1)
    open(p, 'w', encoding='utf-8').write(s)
    print('patched')
else:
    print('no change')
