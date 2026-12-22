import glob
for f in sorted(glob.glob('src/main/assets/satair_web/static/js/*.js')):
    txt = open(f, encoding='utf-8', errors='replace').read()
    for t in ['r2.dev', 'pub-bed5', 'schedule.json', 'schedule', 'matchDays', 'homeScore', 'awayScore', 'team1', 'ysMatchId']:
        c = txt.count(t)
        if not c:
            continue
        print('\nFILE', f[-28:], 'TERM', t, 'COUNT', c)
        idx = -1
        for i in range(min(c, 6)):
            idx = txt.find(t, idx + 1)
            if idx < 0:
                break
            print('  @' + str(idx) + ': ' + txt[max(0, idx - 180):idx + 220].replace('\n', ' '))
