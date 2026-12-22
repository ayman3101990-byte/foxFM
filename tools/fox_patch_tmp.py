import io
import re

MAIN = 'src/main/java/cc/vulpfm/app/MainActivity.java'
JS = 'src/main/assets/satair_web/static/js/main.8230c3b6.js'

# ---------- 1) MainActivity: showTokenDialogUnsafe bottom clipping ----------
print('=== PATCH MainActivity.java ===')
txt = open(MAIN, encoding='utf-8').read()
start = txt.index('private void showTokenDialogUnsafe(final int brand) {')
end = txt.index('/** Applies the preflight result', start)
block = txt[start:end]
orig = block

old_pad = 'root.setPadding(dp(14), dp(16), dp(14), dp(12));'
new_pad = 'root.setPadding(dp(14), dp(16), dp(14), dp(20));'
assert block.count(old_pad) == 1, 'root padding not found once in showTokenDialogUnsafe: %d' % block.count(old_pad)
block = block.replace(old_pad, new_pad)

old_btns = 'root.addView(buttons, new LinearLayout.LayoutParams(-1, -2));'
new_btns = ('LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(-1, -2);\n'
            '        buttonsLp.bottomMargin = dp(6);\n'
            '        root.addView(buttons, buttonsLp);')
assert block.count(old_btns) == 1, 'buttons row not found once: %d' % block.count(old_btns)
block = block.replace(old_btns, new_btns)

old_show = ('        try {\n'
            '            dialog.setContentView(root);\n'
            '            dialog.show();')
new_show = ('        try {\n'
            '            ScrollView dialogScroll = new ScrollView(this);\n'
            '            dialogScroll.setFillViewport(false);\n'
            '            dialogScroll.setVerticalScrollBarEnabled(false);\n'
            '            dialogScroll.addView(root, new ScrollView.LayoutParams(-1, -2));\n'
            '            dialog.setContentView(dialogScroll);\n'
            '            dialog.show();')
assert block.count(old_show) == 1, 'setContentView block not found once: %d' % block.count(old_show)
block = block.replace(old_show, new_show)

assert block != orig
txt = txt[:start] + block + txt[end:]
open(MAIN, 'w', encoding='utf-8').write(txt)
print('MAINACTIVITY_PATCHED')

# ---------- 2) satair_web: show homeScore/awayScore on finished/live cards when present ----------
print('=== PATCH satair_web main.js ===')
js = open(JS, encoding='utf-8').read()

old_ft = r'"ft"===n?(0,_t.jsx)("div",{"data-guess":"ft",className:"flex items-center justify-center bg-gray-800/50 px-2 py-1 rounded-lg border border-gray-700/50",children:(0,_t.jsx)("span",{className:"text-gray-400 font-bold",style:{fontSize:"0.8125rem"},children:"\u0627\u0646\u062a\u0647\u062a"})})'
new_ft = r'"ft"===n?(0,_t.jsx)("div",{"data-guess":"ft",className:"flex items-center justify-center bg-gray-800/50 px-2 py-1 rounded-lg border border-gray-700/50",children:(0,_t.jsx)("span",{className:"text-gray-400 font-bold",style:{fontSize:"0.8125rem"},children:[null!=e.homeScore&&""!==e.homeScore&&null!=e.awayScore&&""!==e.awayScore?e.homeScore+" - "+e.awayScore+" \u00b7 ":"","\u0627\u0646\u062a\u0647\u062a"]})})'
print('ft occurrences:', js.count(old_ft))
assert js.count(old_ft) == 1, 'ft status branch not found once'
js = js.replace(old_ft, new_ft)

old_live = r'children:[(0,_t.jsx)("span",{className:"w-1.5 h-1.5 rounded-full bg-red-500"}),"\u0645\u0628\u0627\u0634\u0631"]})})'
new_live = r'children:[(0,_t.jsx)("span",{className:"w-1.5 h-1.5 rounded-full bg-red-500"}),"\u0645\u0628\u0627\u0634\u0631",null!=e.homeScore&&""!==e.homeScore&&null!=e.awayScore&&""!==e.awayScore?" "+e.homeScore+" - "+e.awayScore:""]})})'
print('live occurrences:', js.count(old_live))
assert js.count(old_live) == 1, 'live status branch not found once'
js = js.replace(old_live, new_live)

open(JS, 'w', encoding='utf-8').write(js)
print('SATAIR_WEB_PATCHED')
