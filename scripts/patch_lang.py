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

anchor="        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-2, -2);\n        subLp.gravity = Gravity.CENTER_HORIZONTAL;\n        subLp.topMargin = -rdp(6);\n        c.addView(subRow, subLp);\n"
ins=anchor+("        listenersChip = tv(listenersString(-1), homeSubInk(), rsp(26), true);\n"
"        listenersChip.setGravity(Gravity.CENTER);\n"
"        LinearLayout.LayoutParams lclp = new LinearLayout.LayoutParams(-2, -2);\n"
"        lclp.gravity = Gravity.CENTER_HORIZONTAL;\n"
"        lclp.topMargin = rdp(8);\n"
"        c.addView(listenersChip, lclp);\n"
"        refreshListeners();\n")
rep(anchor, ins)

rep("    private boolean mandatoryFoxFav(int idx) {",
"    private TextView listenersChip;\n\n"
"    private String listenersString(int n) {\n"
"        String head = Lang.isEn(this) ? \"Listeners: \" : \"المستمعين: \";\n"
"        return (Lang.isEn(this) ? \"\" : \"🎧 \") + head + (n < 0 ? \"—\" : String.valueOf(n));\n"
"    }\n\n"
"    private void refreshListeners() {\n"
"        if (listenersChip == null) return;\n"
"        new Thread(() -> {\n"
"            int n = -1;\n"
"            HttpURLConnection c = null;\n"
"            try {\n"
"                c = (HttpURLConnection) new URL(\"https://vulpfm.cc/api/stats\").openConnection();\n"
"                c.setConnectTimeout(8000);\n"
"                c.setReadTimeout(8000);\n"
"                c.setRequestProperty(\"User-Agent\", \"FoX FM\");\n"
"                if (c.getResponseCode() == 200) {\n"
"                    try (InputStream in = c.getInputStream()) {\n"
"                        ByteArrayOutputStream out = new ByteArrayOutputStream();\n"
"                        byte[] b = new byte[512];\n"
"                        int r;\n"
"                        while ((r = in.read(b)) >= 0 && out.size() < 8192) out.write(b, 0, r);\n"
"                        org.json.JSONObject o = new org.json.JSONObject(out.toString(\"UTF-8\"));\n"
"                        n = o.optInt(\"total_listeners\", -1);\n"
"                    }\n"
"                }\n"
"            } catch (Throwable ignored) { }\n"
"            finally { if (c != null) c.disconnect(); }\n"
"            final int fn = n;\n"
"            if (fn >= 0) runOnUiThread(() -> { if (!isDestroyed() && listenersChip != null) listenersChip.setText(listenersString(fn)); });\n"
"        }).start();\n"
"    }\n\n"
"    private boolean mandatoryFoxFav(int idx) {")

open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
