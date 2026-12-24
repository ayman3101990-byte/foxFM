import re, io
p = 'src/main/java/cc/vulpfm/app/MainActivity.java'
s = open(p, encoding='utf-8').read()
if 'setItem(\\'lang\\'' in s or "setItem('lang'" in s:
    print('already patched')
else:
    needle = 'public void onPageFinished(android.webkit.WebView view, String url) {'
    idx = s.find(needle)
    if idx < 0:
        print('needle not found')
    else:
        ins = ('\n                    try { String lg = Lang.isEn(MainActivity.this) ? "en" : "ar";'
               ' view.evaluateJavascript("(function(){try{localStorage.setItem(\\'lang\\',\\'" + lg + "\\');}catch(e){}})()", null); } catch (Throwable tLg) { }')
        pos = idx + len(needle)
        s = s[:pos] + ins + s[pos:]
        open(p, 'w', encoding='utf-8').write(s)
        print('patched at', pos)
