import glob
import json
import urllib.request

URL = 'https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json'

print('=== SCHEDULE.JSON ===')
try:
    req = urllib.request.Request(URL, headers={'User-Agent': 'Mozilla/5.0'})
    data = json.load(urllib.request.urlopen(req, timeout=60))
    matches = data.get('matches') or []
    print('updatedAt:', data.get('updatedAt'), 'matches:', len(matches))
    by_status = {}
    finished_with_score = []
    live_with_score = []
    finished_no_score = []
    for m in matches:
        st = str(m.get('status', ''))
        by_status[st] = by_status.get(st, 0) + 1
        hs = m.get('homeScore', None)
        as_ = m.get('awayScore', None)
        has = hs not in (None, '') and as_ not in (None, '')
        if st == 'finished':
            if has:
                finished_with_score.append(m)
            else:
                finished_no_score.append(m)
        elif st == 'live' and has:
            live_with_score.append(m)
    print('status counts:', by_status)
    print('finished with score:', len(finished_with_score), 'finished without:', len(finished_no_score), 'live with score:', len(live_with_score))
    print('keys of a finished match:', sorted(finished_with_score[0].keys()) if finished_with_score else 'none')
    for m in finished_with_score[:10]:
        print('FINISHED', m.get('date'), m.get('home'), '-', m.get('away'), '| status=', m.get('status'), '| homeScore=', repr(m.get('homeScore')), '| awayScore=', repr(m.get('awayScore')), '| score=', repr(m.get('score')))
    for m in finished_no_score[:5]:
        print('FINISHED_NO_SCORE', m.get('date'), m.get('home'), '-', m.get('away'), '| homeScore=', repr(m.get('homeScore')), '| awayScore=', repr(m.get('awayScore')))
    if not finished_with_score:
        sample = [m for m in matches if m.get('date') and m.get('date') >= '2026-12-18'][:3]
        for m in sample:
            print('SAMPLE', m.get('date'), m.get('home'), '-', m.get('away'), '| status=', repr(m.get('status')), '| homeScore=', repr(m.get('homeScore')), '| awayScore=', repr(m.get('awayScore')))
except Exception as e:
    print('SCHEDULE ERROR:', e)

print('\n=== SATAIR_WEB JS SEARCH ===')
files = sorted(glob.glob('src/main/assets/satair_web/static/js/*.js'))
terms = ['homeScore', 'awayScore', 'schedule.json', 'finished', 'status', 'score', 'scheduled', 'live']
for f in files:
    try:
        txt = open(f, encoding='utf-8', errors='replace').read()
    except Exception as e:
        print('READ ERROR', f, e)
        continue
    found = {t: txt.count(t) for t in terms if txt.count(t)}
    if not found:
        continue
    print('\nFILE', f, 'size', len(txt), 'counts', found)
    for t in ['homeScore', 'awayScore', 'schedule.json', 'finished']:
        idx = -1
        shown = 0
        while shown < 4:
            idx = txt.find(t, idx + 1)
            if idx < 0:
                break
            s = max(0, idx - 220)
            e = min(len(txt), idx + 260)
            print('  [' + t + ' @' + str(idx) + '] ' + txt[s:e].replace('\n', ' '))
            shown += 1
