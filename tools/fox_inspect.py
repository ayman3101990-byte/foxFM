import glob

files = sorted(glob.glob('src/main/assets/satair_web/static/js/*.js'))
terms = ['homeScore', 'awayScore', 'score', 'scheduled', 'schedule.json', 'status', 'finished', 'live', '\u0627\u0646\u062a\u0647\u062a', '\u0645\u0628\u0627\u0634\u0631', '\u0646\u062a\u064a\u062c\u0629']
for f in files:
    try:
        txt = open(f, encoding='utf-8', errors='replace').read()
    except Exception as e:
        print('READ ERROR', f, e)
        continue
    if 'main.' not in f and '238.' not in f:
        continue
    print('\n==== FILE', f, 'size', len(txt))
    for t in terms:
        c = txt.count(t)
        if not c:
            continue
        print('\n--- TERM', t, 'COUNT', c)
        idx = -1
        for i in range(min(c, 14)):
            idx = txt.find(t, idx + 1)
            if idx < 0:
                break
            s = max(0, idx - 300)
            e = min(len(txt), idx + 380)
            print('  @' + str(idx) + ': ' + txt[s:e].replace('\n', ' '))
