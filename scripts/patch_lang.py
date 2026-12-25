p='src/main/java/cc/vulpfm/app/MainActivity.java'
s=open(p,encoding='utf-8').read()
fails=[]
def rep(old,new,cnt=1):
    global s
    n=s.count(old)
    if n<cnt:
        fails.append(old[:60])
        return
    s=s.replace(old,new,cnt)

rep("        // inner category tabs, horizontally scrollable\n",
"        final EditText rs = new EditText(this);\n"
"        rs.setHint(Lang.isEn(this) ? \"Search station...\" : \"ابحث عن إذاعة...\");\n"
"        rs.setSingleLine(true);\n"
"        rs.setTextColor(TEXT);\n"
"        rs.setHintTextColor(DIM);\n"
"        rs.setTextSize(14f);\n"
"        rs.setBackground(borderBox(LINE, CARD, 1, 14));\n"
"        rs.setPadding(dp(14), dp(10), dp(14), dp(10));\n"
"        radioSearch = rs;\n"
"        rs.addTextChangedListener(new android.text.TextWatcher() {\n"
"            public void beforeTextChanged(CharSequence a1, int a2, int a3, int a4) { }\n"
"            public void onTextChanged(CharSequence a1, int a2, int a3, int a4) { }\n"
"            public void afterTextChanged(android.text.Editable e) {\n"
"                radioQuery = e == null ? \"\" : e.toString().trim();\n"
"                fillRadioList();\n"
"            }\n"
"        });\n"
"        LinearLayout.LayoutParams rslp = new LinearLayout.LayoutParams(-1, -2);\n"
"        rslp.setMargins(0, dp(8), 0, dp(6));\n"
"        c.addView(rs, rslp);\n"
"        // inner category tabs, horizontally scrollable\n")

rep("        java.util.List<RadioCatalog.Entry> visible = catalog.current().category(radioSub);",
"        java.util.List<RadioCatalog.Entry> visible;\n"
"        String rq = radioQuery == null ? \"\" : radioQuery.toLowerCase(java.util.Locale.ROOT);\n"
"        if (!rq.isEmpty()) {\n"
"            visible = new java.util.ArrayList<>();\n"
"            for (RadioCatalog.Entry re : catalog.current().entries) {\n"
"                String nm = (re.displayName(true) + \" \" + re.displayName(false)).toLowerCase(java.util.Locale.ROOT);\n"
"                if (nm.contains(rq)) visible.add(re);\n"
"            }\n"
"        } else {\n"
"            visible = catalog.current().category(radioSub);\n"
"        }")

rep("    private void buildRadios(LinearLayout p) {",
"    private EditText radioSearch;\n    private String radioQuery = \"\";\n\n"
"    private void buildRadios(LinearLayout p) {")

open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
