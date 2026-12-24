import io, os

p = 'app/src/main/java/cc/vulpfm/app/MainActivity.java'
if not os.path.exists(p):
    p = 'src/main/java/cc/vulpfm/app/MainActivity.java'
s = open(p, encoding='utf-8').read()

old = 'String want = isDark ? "dark" : "light";'
new = ('String want = isDark ? "dark" : "light";\n                    String lg = Lang.isEn(MainActivity.this) ? "en" : "ar";\n'
       '                    view.evaluateJavascript("(function(){try{localStorage.setItem(\\'lang\\',\\'" + lg + "\\');}catch(e){}})()", null);')

if 'setItem(\\'lang\\'' not in s and old in s:
    s = s.replace(old, new, 1)
    open(p, 'w', encoding='utf-8').write(s)
    print('patched')
else:
    print('no change')
