p='src/main/java/cc/vulpfm/app/AnisAccess.java'
s=open(p,encoding='utf-8').read()
fails=[]
def rep(old,new,cnt=1):
    global s
    n=s.count(old)
    if n<cnt:
        fails.append(old[:70])
        return
    s=s.replace(old,new,cnt)
rep("                String t = restored.trim();", "                String t = FoxAccess.clean(restored);")
rep("            String t = input == null ? \"\" : input.trim();", "            String t = FoxAccess.clean(input);")
open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
