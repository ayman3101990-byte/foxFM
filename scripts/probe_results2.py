import json
import re
import urllib.request


def ctx(text, token, width=300, maxhits=8):
    out = []
    for i, m in enumerate(re.finditer(re.escape(token), text)):
        if i >= maxhits:
            break
        s = max(0, m.start() - width // 2)
        e = min(len(text), m.end() + width // 2)
        out.append(text[s:e].replace('\n', ' '))
    return out


t = open('src/main/assets/satair_web/static/js/main.8230c3b6.js', encoding='utf-8', errors='ignore').read()
for tok in ['homeScore', 'awayScore', 'r2.dev', 'pub-bed5fe', 'matchDays', 'satair-6983b', 'postMessage', 'schedule']:
    print('=== main.js:', tok, len(re.findall(re.escape(tok), t)))
    for c in ctx(t, tok, 320, 6):
        print('  ...', c)

j = open('src/main/java/cc/vulpfm/app/MainActivity.java', encoding='utf-8', errors='ignore').read()
for tok in ['satair_web', 'MatchScore', 'schedule.json', 'androidplatform', 'evaluateJavascript', 'addJavascriptInterface', 'homeScore', 'awayScore', 'ScheduleClient']:
    print('=== MainActivity:', tok, len(re.findall(re.escape(tok), j)))
    for c in ctx(j, tok, 340, 8):
        print('  ...', c)

tj = json.load(open('src/main/assets/satair_web/data/teams.json', encoding='utf-8'))
print('teams.json type', type(tj).__name__, 'len', len(tj))
if isinstance(tj, dict):
    ks = list(tj.keys())[:3]
    print('keys sample', ks)
    for k in ks:
        print(' entry', k, json.dumps(tj[k], ensure_ascii=False)[:400])
else:
    for e in tj[:3]:
        print(' entry', json.dumps(e, ensure_ascii=False)[:400])


def fetch(url, ref='https://www.livescore.com/'):
    req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36', 'Accept': 'application/json', 'Referer': ref})
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return r.status, r.read()
    except Exception as e:
        return getattr(e, 'code', 'ERR'), str(e).encode()

for d in ['20261220', '20261221', '20261222']:
    u = 'https://prod-public-api.livescore.com/v1/api/app/date/soccer/%s/3?locale=en' % d
    st, b = fetch(u)
    print('LIVESCORE', d, st, len(b))
    if st == 200:
        data = json.loads(b)
        evs = []
        for stg in data.get('Stages') or []:
            for e in stg.get('Events') or []:
                evs.append(e)
        print(' events', len(evs), 'top keys', list(data.keys())[:10])
        for e in evs[:4]:
            t1 = (e.get('T1') or [{}])[0].get('Nm')
            t2 = (e.get('T2') or [{}])[0].get('Nm')
            print('  ev', t1, '|', t2, '| Esd', e.get('Esd'), '| Eps', e.get('Eps'), '| Tr1', e.get('Tr1'), 'Tr2', e.get('Tr2'))
        names = [((e.get('T1') or [{}])[0].get('Nm'), (e.get('T2') or [{}])[0].get('Nm'), e.get('Eps'), e.get('Tr1'), e.get('Tr2')) for e in evs]
        for kw in ['Pyramids', 'Zamalek', 'Ahly', 'Esperance', 'Belouizdad', 'Hilal', 'Ittihad', 'Fenerbahce', 'Galatasaray', 'Lazio', 'Roma']:
            hits = [n for n in names if kw.lower() in ((n[0] or '') + ' ' + (n[1] or '')).lower()]
            print('  KW', kw, hits[:3])
    else:
        print(' body', b[:200])
