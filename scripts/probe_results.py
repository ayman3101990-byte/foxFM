import collections
import json
import re
import urllib.parse
import urllib.request


print('=== schedule.json analysis ===')
d = json.load(open('schedule.json', encoding='utf-8'))
ms = d.get('matches', [])
print('top keys:', list(d.keys()))
print('updatedAt:', d.get('updatedAt'), 'source:', d.get('source'), 'count:', len(ms))
print('match keys:', sorted(ms[0].keys()))
print('status:', dict(collections.Counter(m.get('status') for m in ms)))
dates = collections.Counter(m.get('date') for m in ms)
print('dates:', dict(sorted(dates.items())))
print('leagues:', collections.Counter(m.get('league') for m in ms).most_common(25))
print('sports:', dict(collections.Counter(m.get('sport') for m in ms)))
print('scores nonempty:', sum(1 for m in ms if str(m.get('homeScore', '')) != '' or str(m.get('awayScore', '')) != ''))
print('satairId present:', sum(1 for m in ms if m.get('satairId')))
for m in ms[:6]:
    print('SAMPLE', m['date'], m['time'], m.get('riyadhTime'), m.get('league'), '|', m.get('home'), '|', m.get('homeEn'), '|', m.get('away'), '|', m.get('awayEn'), '|', m.get('satairId'))

for day in ['2026-12-19', '2026-12-20', '2026-12-21', '2026-12-22', '2026-12-23']:
    sel = [m for m in ms if m.get('date') == day]
    print('DAY', day, len(sel))
    for m in sel[:20]:
        print('  ', m['time'], m.get('league'), '::', m.get('home'), '/', m.get('homeEn'), 'vs', m.get('away'), '/', m.get('awayEn'))

print('=== grep app code ===')

def grep(path, pats):
    try:
        t = open(path, encoding='utf-8', errors='ignore').read()
    except Exception as e:
        print('no file', path, e)
        return
    print('--', path, 'len', len(t))
    for p in pats:
        hits = re.findall(p, t)
        print('  pat', p, 'hits', len(hits), hits[:6])

grep('src/main/assets/satair_web/static/js/main.8230c3b6.js', [r'schedule\.json', r'homeScore', r'awayScore', r'satair', r'fetch\([^)]{0,60}', r'XMLHttpRequest'])
grep('src/main/assets/satair_web/index.html', [r'https?://[A-Za-z0-9.-]+', r'\./static/[A-Za-z0-9./_-]+'])
grep('src/main/java/cc/vulpfm/app/MainActivity.java', [r'satair_web[^"\']*', r'schedule\.json', r'MatchScore', r'loadUrl\([^)]{0,90}\)'])
grep('src/main/java/cc/vulpfm/app/ScheduleClient.java', [r'schedule\.json', r'pub-bed5fe4f[^"]*', r'homeScore', r'awayScore'])

t = open('src/main/assets/satair_web/static/js/main.8230c3b6.js', encoding='utf-8', errors='ignore').read()
hosts = collections.Counter(re.findall(r'https?://([A-Za-z0-9.-]+)', t))
print('MAIN_JS_HOSTS:', hosts.most_common(30))
api = sorted(set(re.findall(r'["\'](/api/[A-Za-z0-9/_?=&.{}:-]{0,100})["\']', t)))
print('MAIN_JS_APIPATHS:', api[:100])
for kw in ['schedule', 'results', 'scores', 'matches', 'data/', 'version.json', 'channels.json']:
    idxs = [mm.start() for mm in re.finditer(re.escape(kw), t)][:5]
    print('KW', kw, 'count', len(re.findall(re.escape(kw), t)), 'ctx', [t[max(0, i-60):i+80].replace('\n', ' ') for i in idxs])

print('=== source probes ===')

def fetch(url, headers=None, timeout=20):
    hdr = headers or {'User-Agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36', 'Accept': 'application/json,text/plain,*/*'}
    req = urllib.request.Request(url, headers=hdr)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read()
    except Exception as e:
        return getattr(e, 'code', 'ERR'), str(e).encode()

for u in [
    'https://www.thesportsdb.com/api/v1/json/3/eventsday.php?d=2026-12-21&s=Soccer',
    'https://www.thesportsdb.com/api/v1/json/3/eventsday.php?d=2026-12-22&s=Soccer',
    'https://www.thesportsdb.com/api/v1/json/3/livescore.php?s=Soccer',
]:
    code, b = fetch(u)
    print('TSDB', code, len(b), u)
    try:
        j = json.loads(b)
        evs = j.get('events') or j.get('results') or j.get('livescore') or []
        if isinstance(evs, dict):
            evs = list(evs.values())[0] if evs else []
        print('   events:', len(evs))
        for e in evs[:4]:
            print('   ev:', {k: e.get(k) for k in ('strEvent', 'strHomeTeam', 'strAwayTeam', 'intHomeScore', 'intAwayScore', 'strStatus', 'strProgress', 'strLeague', 'dateEvent', 'strTimestamp')})
    except Exception as ex:
        print('   parse err', ex, b[:240])

for u in [
    'https://api.sofascore.com/api/v1/sport/football/scheduled-events/2026-12-21',
    'https://www.sofascore.com/api/v1/sport/football/scheduled-events/2026-12-21',
    'https://api.sofascore.com/api/v1/sport/football/events/live',
]:
    code, b = fetch(u)
    print('SOFA', code, len(b), u)
    if code == 200:
        try:
            j = json.loads(b)
            evs = j.get('events', [])
            print('   events:', len(evs))
            for e in evs[:2]:
                print('   ev:', e.get('homeTeam', {}).get('name'), e.get('awayTeam', {}).get('name'), e.get('homeScore'), e.get('awayScore'), e.get('status'))
        except Exception as ex:
            print('   err', ex)

print('=== done ===')
