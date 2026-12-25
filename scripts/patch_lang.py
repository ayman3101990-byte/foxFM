p='src/main/assets/satair_web/static/js/fox-ui-map.js'
s=open(p,encoding='utf-8').read()
fails=[]
old="var HIDE_TEXTS = ['\\u0625\\u062e\\u0641\\u0627\\u0621 \\u0627\\u0644\\u0628\\u0637\\u0648\\u0644\\u0629', 'Hide competition'];"
new="var HIDE_TEXTS = ['\\u0625\\u062e\\u0641\\u0627\\u0621 \\u0627\\u0644\\u0628\\u0637\\u0648\\u0644\\u0629', 'Hide competition', '\\u0631\\u062c\\u0648\\u0639', 'Back'];"
if old not in s:
    fails.append('hide_texts')
else:
    s=s.replace(old,new,1)
open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
