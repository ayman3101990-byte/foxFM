import os

jp = 'src/main/java/cc/vulpfm/app/MainActivity.java'
src = open(jp, encoding='utf-8').read()


def rep(old, new, s, count=1):
    if old not in s:
        raise SystemExit('MISSING: ' + old[:120])
    return s.replace(old, new, count)

# verify previous token fix is on main
if 'showTokenDialogFallback' not in src or 'int ch = svc.getChannel();' not in src:
    raise SystemExit('TOKEN_FIX_NOT_ON_MAIN')

# 1) styleTokenBtn sizing
src = rep('            btn.setPadding(dp(4), dp(4), dp(4), dp(4));\n            btn.setMinHeight(dp(44));\n            btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);\n            if (Build.VERSION.SDK_INT >= 26) {\n                btn.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);\n            }\n            btn.setBackground(gradientBox(c1, c2, 12));', '            btn.setPadding(dp(3), dp(2), dp(3), dp(2));\n            btn.setMinHeight(dp(44));\n            btn.setMinimumHeight(dp(44));\n            btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f);\n            if (Build.VERSION.SDK_INT >= 26) {\n                btn.setAutoSizeTextTypeUniformWithConfiguration(7, 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP);\n            }\n            btn.setBackground(gradientBox(c1, c2, 14));', src)

# 2) dialog root padding, border, button heights/weights/margins
src = src.replace('root.setPadding(dp(20), dp(16), dp(20), dp(12));', 'root.setPadding(dp(14), dp(16), dp(14), dp(12));')
src = rep('root.setBackground(borderBox(brandA, CARD, 2, 16));', 'root.setBackground(borderBox(brandA, CARD, 1, 22));', src)
src = rep('LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, dp(44), 1.35f);', 'LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, dp(46), 1.25f);', src)
src = rep('bp1.setMargins(dp(3), dp(10), dp(3), 0);', 'bp1.setMargins(dp(4), dp(10), dp(4), 0);', src)
src = rep('LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(44), 0.9f);', 'LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(46), 0.85f);', src)
src = rep('bp2.setMargins(dp(3), dp(10), dp(3), 0);', 'bp2.setMargins(dp(4), dp(10), dp(4), 0);', src)
src = rep('LinearLayout.LayoutParams bp3 = new LinearLayout.LayoutParams(0, dp(44), 1.35f);', 'LinearLayout.LayoutParams bp3 = new LinearLayout.LayoutParams(0, dp(46), 1.3f);', src)
src = rep('bp3.setMargins(dp(3), dp(10), dp(3), 0);', 'bp3.setMargins(dp(4), dp(10), dp(4), 0);', src)

# 3) token dialog window: transparent background + 94% width so rounded corners are not clipped
src = rep('        try {\n            dialog.setContentView(root);\n            dialog.show();\n        } catch (Throwable t) {', '        try {\n            dialog.setContentView(root);\n            dialog.show();\n            try {\n                android.view.Window dw = dialog.getWindow();\n                if (dw != null) {\n                    dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));\n                    dw.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.WRAP_CONTENT);\n                    android.view.WindowManager.LayoutParams wlp = dw.getAttributes();\n                    wlp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.94f);\n                    dw.setAttributes(wlp);\n                }\n            } catch (Throwable ignored) { }\n        } catch (Throwable t) {', src)

open(jp, 'w', encoding='utf-8').write(src)
print('MAIN_OK')

mp = 'src/main/java/cc/vulpfm/app/MangoTab.java'
mt = open(mp, encoding='utf-8').read()
mt = rep('toast(s("Could not save the order", "Could not save the order"));', 'toast(s("تعذّر حفظ الترتيب", "Could not save the order"));', mt)
open(mp, 'w', encoding='utf-8').write(mt)
print('MANGO_AR_OK')

if os.path.exists('scripts/final_fixes.py'):
    os.remove('scripts/final_fixes.py')
