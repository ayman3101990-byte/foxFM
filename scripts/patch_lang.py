p='src/main/java/cc/vulpfm/app/MainActivity.java'
s=open(p,encoding='utf-8').read()
fails=[]
def rep(old,new,cnt=1):
    global s
    n=s.count(old)
    if n<cnt:
        fails.append(old[:70].replace('\n',' | '))
        return
    s=s.replace(old,new,cnt)

rep("    private void toggleTheme() {\n        String next = \"dark\".equals(themeMode()) ? \"light\" : \"dark\";\n        prefs().edit().putString(\"theme_mode\", next).apply();\n        recreate();\n    }",
    "    private void toggleTheme() {\n        String next = \"dark\".equals(themeMode()) ? \"light\" : \"dark\";\n        prefs().edit().putString(\"theme_mode\", next).putInt(\"keepTab\", curTab).apply();\n        recreate();\n    }")

rep("        p.setOnClickListener(v -> { Lang.setEn(this, !Lang.isEn(this)); recreate(); });",
    "        p.setOnClickListener(v -> { prefs().edit().putInt(\"keepTab\", curTab).apply(); Lang.setEn(this, !Lang.isEn(this)); recreate(); });")

rep("            buildPendingTabs();\n            refreshTokenBadges();",
    "            buildPendingTabs();\n            {\n                int kt = prefs().getInt(\"keepTab\", 0);\n                if (kt > 0 && kt < TAB_COUNT) { prefs().edit().remove(\"keepTab\").apply(); selectTab(kt); }\n            }\n            refreshTokenBadges();")

open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
