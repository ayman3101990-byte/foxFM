p='src/main/java/cc/vulpfm/app/FoxAccess.java'
s=open(p,encoding='utf-8').read()
fails=[]
def rep(old,new,cnt=1):
    global s
    n=s.count(old)
    if n<cnt:
        fails.append(old[:70].replace('\n',' | '))
        return
    s=s.replace(old,new,cnt)

rep("final class FoxAccess {\n",
    "final class FoxAccess {\n"
    "    /** 1.6.22: strips spaces, newlines, direction marks and any non-token character. */\n"
    "    static String clean(String input) {\n"
    "        if (input == null) return \"\";\n"
    "        StringBuilder sb = new StringBuilder();\n"
    "        for (int i = 0; i < input.length(); i++) {\n"
    "            char c = input.charAt(i);\n"
    "            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.') sb.append(c);\n"
    "        }\n"
    "        return sb.toString();\n"
    "    }\n")

rep("        String t = input == null ? \"\" : input.trim();", "        String t = clean(input);", 2)
rep("                String t = restored.trim();", "                String t = clean(restored);")

open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
