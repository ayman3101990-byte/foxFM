#!/usr/bin/env python3
"""Fox FM 1.6.18 (versionCode 177) patch:
- MangoTab: login field hint overlap fixed for all fields (email/phone/password/code),
  phone login now sends the account exactly like the MetaMango website password login
  (countrycode-digits, e.g. 967-774371177 into the username field), right error text.
- MainActivity: Fox/Anis token dialog, remove-token dialog and get-token dialog span the
  full screen width with no outer margins (transparent window, decor margins 0,
  wlp.width MATCH_PARENT, inner padding 12-14dp only).
- build.gradle: 1.6.18 / 177. build.yml: output names 1.6.18.
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def edit(path, pairs):
    p = ROOT / path
    s = p.read_text(encoding="utf-8")
    for old, new in pairs:
        n = s.count(old)
        if n != 1:
            raise SystemExit(f"pattern count {n} in {path}: {old[:90]!r}")
        s = s.replace(old, new)
    p.write_text(s, encoding="utf-8")
    print("patched", path, len(pairs), "blocks")


# ------------------------------------------------------------------ MangoTab
mango = "src/main/java/cc/vulpfm/app/MangoTab.java"
edit(mango, [
    (
        "    private EditText field(LinearLayout parent, String hint, int inputType, int imeOptions) {\n"
        "        EditText e = new EditText(a);\n"
        "        e.setHint(hint);\n"
        "        e.setHintTextColor(cDim());\n"
        "        e.setTextColor(cText());\n"
        "        Ui.textSize(e, 15f);\n"
        "        e.setSingleLine(true);\n"
        "        e.setInputType(inputType);\n"
        "        e.setImeOptions(imeOptions);\n"
        "        e.setBackground(borderBox(cLine(), cField(), 1, 14));\n"
        "        e.setPadding(dp(14), dp(12), dp(14), dp(12));\n"
        "        e.setSaveEnabled(false);\n"
        "        e.setContentDescription(hint);\n"
        "        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);\n"
        "        lp.setMargins(0, dp(12), 0, 0);\n"
        "        parent.addView(e, lp);\n"
        "        return e;\n"
        "    }\n",
        "    private EditText field(LinearLayout parent, String hint, int inputType, int imeOptions) {\n"
        "        EditText e = new EditText(a);\n"
        "        e.setHint(hint);\n"
        "        e.setHintTextColor(cDim());\n"
        "        e.setTextColor(cText());\n"
        "        Ui.textSize(e, 15f);\n"
        "        e.setSingleLine(true);\n"
        "        e.setGravity(Gravity.CENTER_VERTICAL);\n"
        "        e.setIncludeFontPadding(true);\n"
        "        e.setInputType(inputType);\n"
        "        e.setImeOptions(imeOptions);\n"
        "        e.setBackground(borderBox(cLine(), cField(), 1, 14));\n"
        "        e.setPadding(dp(14), dp(14), dp(14), dp(14));\n"
        "        e.setMinHeight(dp(54));\n"
        "        e.setSaveEnabled(false);\n"
        "        e.setContentDescription(hint);\n"
        "        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);\n"
        "        lp.setMargins(0, dp(12), 0, 0);\n"
        "        parent.addView(e, lp);\n"
        "        return e;\n"
        "    }\n",
    ),
    (
        "        emailField = new EditText(a);\n"
        "        emailField.setHintTextColor(cDim());\n"
        "        emailField.setTextColor(cText());\n"
        "        Ui.textSize(emailField, 15f);\n"
        "        emailField.setSingleLine(true);\n"
        "        emailField.setImeOptions(EditorInfo.IME_ACTION_NEXT);\n"
        "        emailField.setBackground(borderBox(cLine(), cField(), 1, 14));\n"
        "        emailField.setPadding(dp(14), dp(12), dp(14), dp(12));\n"
        "        emailField.setSaveEnabled(false);\n",
        "        emailField = new EditText(a);\n"
        "        emailField.setHintTextColor(cDim());\n"
        "        emailField.setTextColor(cText());\n"
        "        Ui.textSize(emailField, 15f);\n"
        "        emailField.setSingleLine(true);\n"
        "        emailField.setGravity(Gravity.CENTER_VERTICAL);\n"
        "        emailField.setIncludeFontPadding(true);\n"
        "        emailField.setImeOptions(EditorInfo.IME_ACTION_NEXT);\n"
        "        emailField.setBackground(borderBox(cLine(), cField(), 1, 14));\n"
        "        emailField.setPadding(dp(14), dp(14), dp(14), dp(14));\n"
        "        emailField.setMinHeight(dp(54));\n"
        "        emailField.setSaveEnabled(false);\n",
    ),
    (
        "        String rawAccount = emailField.getText().toString().trim();\n"
        "        if (loginPhone && !rawAccount.startsWith(\"+\")) {\n"
        "            String digits = rawAccount.startsWith(\"0\") ? rawAccount.substring(1) : rawAccount;\n"
        "            rawAccount = \"+\" + phoneCode + digits;\n"
        "        }\n"
        "        final String email = rawAccount;\n",
        "        String rawAccount = emailField.getText().toString().trim();\n"
        "        if (loginPhone) {\n"
        "            // MetaMango website password login: a phone account is sent as the username\n"
        "            // \"countrycode-digits\" (e.g. 967-774371177), never with a leading '+'.\n"
        "            String digits = rawAccount.replaceAll(\"[^0-9]\", \"\");\n"
        "            if (digits.startsWith(\"00\")) digits = digits.substring(2);\n"
        "            if (digits.startsWith(phoneCode) && digits.length() > phoneCode.length())\n"
        "                digits = digits.substring(phoneCode.length());\n"
        "            if (digits.startsWith(\"0\")) digits = digits.substring(1);\n"
        "            if (digits.isEmpty()) {\n"
        "                setLoginError(s(\"أدخل رقم الهاتف أولاً\", \"Enter your phone number first\"));\n"
        "                return;\n"
        "            }\n"
        "            rawAccount = phoneCode + \"-\" + digits;\n"
        "        }\n"
        "        final String email = rawAccount;\n",
    ),
    (
        "        if (\"I1301\".equals(code)) return \"لا يوجد حساب بهذا البريد الإلكتروني\";\n",
        "        if (\"I1301\".equals(code)) return loginPhone ? \"لا يوجد حساب بهذا الرقم\" : \"لا يوجد حساب بهذا البريد الإلكتروني\";\n",
    ),
])

# ------------------------------------------------------------------ MainActivity
main = "src/main/java/cc/vulpfm/app/MainActivity.java"
helper = (
    "    /** 1.6.18: shows a dialog window edge to edge: no outer margins on the dialog box. */\n"
    "    private void makeDialogFullWidth(Dialog dialog) {\n"
    "        try {\n"
    "            android.view.Window dw = dialog.getWindow();\n"
    "            if (dw == null) return;\n"
    "            dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));\n"
    "            dw.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT,\n"
    "                    android.view.WindowManager.LayoutParams.WRAP_CONTENT);\n"
    "            android.view.WindowManager.LayoutParams wlp = dw.getAttributes();\n"
    "            wlp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;\n"
    "            wlp.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;\n"
    "            wlp.horizontalMargin = 0f;\n"
    "            wlp.verticalMargin = 0f;\n"
    "            if (android.os.Build.VERSION.SDK_INT >= 30) {\n"
    "                try { wlp.setFitInsetsTypes(0); } catch (Throwable ignored) { }\n"
    "            }\n"
    "            dw.setAttributes(wlp);\n"
    "            android.view.View decor = dw.getDecorView();\n"
    "            if (decor != null) {\n"
    "                decor.setPadding(0, 0, 0, 0);\n"
    "                android.view.ViewGroup.LayoutParams dlp = decor.getLayoutParams();\n"
    "                if (dlp instanceof android.view.ViewGroup.MarginLayoutParams) {\n"
    "                    ((android.view.ViewGroup.MarginLayoutParams) dlp).setMargins(0, 0, 0, 0);\n"
    "                    decor.setLayoutParams(dlp);\n"
    "                } else if (dlp != null) {\n"
    "                    dlp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;\n"
    "                    decor.setLayoutParams(dlp);\n"
    "                }\n"
    "            }\n"
    "        } catch (Throwable ignored) { }\n"
    "    }\n\n"
)
edit(main, [
    (
        "    private void showTokenDialog() { showTokenDialog(BRAND_FOX); }\n",
        helper + "    private void showTokenDialog() { showTokenDialog(BRAND_FOX); }\n",
    ),
    (
        "        box.setPadding(dp(10), dp(12), dp(10), dp(12));\n",
        "        box.setPadding(dp(14), dp(12), dp(14), dp(12));\n",
    ),
    (
        "        root.setPadding(dp(10), dp(12), dp(10), dp(12));\n",
        "        root.setPadding(dp(14), dp(12), dp(14), dp(12));\n",
    ),
    (
        "        confirm.setContentView(box);\n"
        "        confirm.show();\n"
        "        try {\n"
        "            android.view.Window dw = confirm.getWindow();\n"
        "            if (dw != null) {\n"
        "                dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));\n"
        "                dw.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT,\n"
        "                        android.view.WindowManager.LayoutParams.WRAP_CONTENT);\n"
        "                android.view.WindowManager.LayoutParams wlp = dw.getAttributes();\n"
        "                wlp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.98f);\n"
        "                dw.setAttributes(wlp);\n"
        "            }\n"
        "        } catch (Throwable ignored) { }\n",
        "        confirm.setContentView(box);\n"
        "        confirm.show();\n"
        "        makeDialogFullWidth(confirm);\n",
    ),
    (
        "            dialog.setContentView(root);\n"
        "            dialog.show();\n"
        "            try {\n"
        "                android.view.Window dw = dialog.getWindow();\n"
        "                if (dw != null) {\n"
        "                    dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));\n"
        "                    dw.setDimAmount(0.65f);\n"
        "                    android.view.WindowManager.LayoutParams wlp = dw.getAttributes();\n"
        "                    wlp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;\n"
        "                    dw.setAttributes(wlp);\n"
        "                }\n"
        "            } catch (Throwable ignored) { }\n",
        "            dialog.setContentView(root);\n"
        "            dialog.show();\n"
        "            makeDialogFullWidth(dialog);\n"
        "            try { if (dialog.getWindow() != null) dialog.getWindow().setDimAmount(0.65f); } catch (Throwable ignored) { }\n",
    ),
    (
        "        dialog.setContentView(root);\n"
        "        dialog.show();\n"
        "    }\n"
        "\n"
        "    /** Manual token dialog (android.app.Dialog + TextView buttons): no AlertDialog.Builder,\n",
        "        dialog.setContentView(root);\n"
        "        dialog.show();\n"
        "        makeDialogFullWidth(dialog);\n"
        "    }\n"
        "\n"
        "    /** Manual token dialog (android.app.Dialog + TextView buttons): no AlertDialog.Builder,\n",
    ),
    (
        "            dialog.setContentView(dialogScroll);\n"
        "            dialog.show();\n"
        "            try {\n"
        "                android.view.Window dw = dialog.getWindow();\n"
        "                if (dw != null) {\n"
        "                    dw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));\n"
        "                    dw.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.WRAP_CONTENT);\n"
        "                    android.view.WindowManager.LayoutParams wlp = dw.getAttributes();\n"
        "                    wlp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.98f);\n"
        "                    dw.setAttributes(wlp);\n"
        "                }\n"
        "            } catch (Throwable ignored) { }\n",
        "            dialog.setContentView(dialogScroll);\n"
        "            dialog.show();\n"
        "            makeDialogFullWidth(dialog);\n",
    ),
])

# ------------------------------------------------------------------ build.gradle
edit("build.gradle", [
    ("        versionCode 176\n        versionName \"1.6.17\"\n",
     "        versionCode 177\n        versionName \"1.6.18\"\n"),
])

# ------------------------------------------------------------------ build.yml
p = ROOT / ".github/workflows/build.yml"
s = p.read_text(encoding="utf-8")
if "1.6.16" not in s:
    raise SystemExit("build.yml: no 1.6.16 names found")
s = s.replace("1.6.16", "1.6.18")
p.write_text(s, encoding="utf-8")
print("patched .github/workflows/build.yml names -> 1.6.18")
print("OK")
