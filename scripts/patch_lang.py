import re
p = 'src/main/java/cc/vulpfm/app/MainActivity.java'
s = open(p, encoding='utf-8').read()
diag = []
diag.append('len=%d' % len(s))
diag.append('has_lang_marker=%s' % ("setItem('lang'" in s))
diag.append('count_onPageFinished=%d' % s.count('onPageFinished'))
diag.append('count_WebViewClient=%d' % s.count('WebViewClient'))
i = s.find('onPageFinished')
diag.append('ctx=' + s[max(0, i-200):i+200].replace('\n', ' ') if i >= 0 else 'ctx=none')
open('scripts/_diag.txt', 'w', encoding='utf-8').write('\n'.join(diag))
print('\n'.join(diag)[:500])
