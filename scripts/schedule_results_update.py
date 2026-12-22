#!/usr/bin/env python3
"""Fox FM - schedule.json results updater. Reads schedule.json (R2), fetches match
results/status from the public Livescore feed and writes back status/homeScore/awayScore
while keeping every other field of each match untouched. Fail-safe: uploads only when
the source returned events AND something changed.
"""
import json
import os
import re
import subprocess
import sys
import time
import unicodedata
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone

SCHEDULE_FILE = 'schedule.json'
CACHE_FILE = 'results_cache.json'
OUT_FILE = 'schedule_out.json'
LIVESCORE_API = 'https://prod-public-api.livescore.com/v1/api/app/date/soccer/%s/3?locale=en'
UA = ('Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 '
      '(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36')
RIYADH = timezone(timedelta(hours=3))
MAX_DATES = 5

STOP_TOKENS = {'fc', 'cf', 'sc', 'ac', 'ca', 'cd', 'cs', 'club', 'the', 'de', 'of', 'al', 'el', 'as', 'ss',
               'us', 'sv', 'tsv', 'vfl', 'vfb', 'bk', 'if', 'fk', 'sk', 'nk', 'hnk', 'krc', 'rsc', 'afc'}
TOKEN_ALIASES = {'utd': ['united'], 'est': ['esperance'], 'st': ['saint'], 'ste': ['saint']}
FINISHED = {'ft', 'aet', 'ap', 'awd', 'wo', 'after et', 'after pen', 'after penalties'}
POSTPONED = {'postponed', 'pst', 'cancelled', 'canceled', 'abandoned', 'susp', 'suspended', 'int', 'interrupted'}


def norm_name(name):
    t = (name or '').strip().lower()
    t = unicodedata.normalize('NFKD', t)
    t = ''.join(ch for ch in t if not unicodedata.combining(ch))
    return re.sub(r'[^a-z0-9]+', ' ', t).strip()


def name_tokens(name):
    toks = [t for t in norm_name(name).split() if len(t) > 1 and t not in STOP_TOKENS]
    return toks or [t for t in norm_name(name).split() if t]


def _tok_match(a, b):
    if a == b or (len(a) >= 4 and b.startswith(a)) or (len(b) >= 4 and a.startswith(b)):
        return True
    for alt in TOKEN_ALIASES.get(a, []):
        if alt == b or (len(alt) >= 4 and (b.startswith(alt) or alt.startswith(b))):
            return True
    for alt in TOKEN_ALIASES.get(b, []):
        if alt == a or (len(alt) >= 4 and (a.startswith(alt) or alt.startswith(a))):
            return True
    return False


def team_similarity(a, b):
    ta, tb = name_tokens(a), name_tokens(b)
    if not ta or not tb:
        return 0.0
    short, long_ = (ta, tb) if len(ta) <= len(tb) else (tb, ta)
    return sum(1 for tok in short if any(_tok_match(tok, o) for o in long_)) / float(len(short))


def parse_esd(value):
    s = str(value or '').strip()
    if len(s) >= 12 and s[:12].isdigit():
        return '%s-%s-%s' % (s[0:4], s[4:6], s[6:8]), '%s:%s' % (s[8:10], s[10:12])
    return '', ''


def fetch_livescore(date_str):
    ymd = str(date_str).replace('-', '')
    url = LIVESCORE_API % ymd
    last = ''
    for attempt in range(2):
        try:
            req = urllib.request.Request(url, headers={'User-Agent': UA, 'Accept': 'application/json',
                                                       'Referer': 'https://www.livescore.com/'})
            with urllib.request.urlopen(req, timeout=20) as r:
                data = json.loads(r.read().decode('utf-8', 'replace'))
            events = []
            for stage in data.get('Stages') or []:
                for e in stage.get('Events') or []:
                    t1 = (e.get('T1') or [{}])[0].get('Nm') or ''
                    t2 = (e.get('T2') or [{}])[0].get('Nm') or ''
                    d, t = parse_esd(e.get('Esd'))
                    events.append({'date': d or date_str, 'time': t, 'home': t1, 'away': t2,
                                   'eps': str(e.get('Eps') or '').strip(), 'tr1': e.get('Tr1'), 'tr2': e.get('Tr2')})
            return events, True
        except Exception as ex:
            last = str(ex)
            time.sleep(0.8 + 0.4 * attempt)
    print('  livescore %s failed: %s' % (date_str, last))
    return [], False


def event_status(ev):
    eps = str(ev.get('eps') or '').strip()
    low = eps.lower()
    if low in FINISHED or low.startswith('ft'):
        return 'finished'
    if low in ('ns', 'not started', ''):
        return 'scheduled'
    if low in POSTPONED:
        return 'postponed'
    if low in ('ht', 'half time', 'half-time') or "'" in eps or any(c.isdigit() for c in eps) or low in ('et', 'live', 'pen'):
        return 'live'
    if ev.get('tr1') not in (None, '') and ev.get('tr2') not in (None, ''):
        return 'live'
    return 'scheduled'


def to_int_score(v):
    if v is None or v == '':
        return None
    try:
        return int(str(v).strip())
    except Exception:
        return None


def time_minutes(hhmm):
    try:
        parts = str(hhmm).strip().split(':')
        return int(parts[0]) * 60 + int(parts[1])
    except Exception:
        return -10 ** 6


def best_event(match, events):
    m_date = match.get('date') or ''
    m_time = time_minutes(match.get('time') or '')
    home_en = match.get('homeEn') or ''
    away_en = match.get('awayEn') or ''
    best, best_score = None, 0.0
    for ev in events or []:
        if ev.get('date') != m_date:
            continue
        diff = abs(time_minutes(ev.get('time') or '') - m_time)
        if diff > 90:
            continue
        # Orientation A: Arabic home/away already match livescore home/away; homeEn/awayEn may be swapped.
        a1 = team_similarity(home_en, ev.get('home') or '')
        a2 = team_similarity(away_en, ev.get('away') or '')
        b1 = team_similarity(home_en, ev.get('away') or '')
        b2 = team_similarity(away_en, ev.get('home') or '')
        orient = None
        if a1 >= 0.5 and a2 >= 0.5 and (a1 + a2) >= (b1 + b2):
            orient = min(a1, a2)
        elif b1 >= 0.5 and b2 >= 0.5:
            orient = min(b1, b2)
        elif a1 >= 0.5 and a2 >= 0.5:
            orient = min(a1, a2)
        if orient is None:
            continue
        score = orient - diff * 0.001
        if score > best_score:
            best, best_score = ev, score
    return best


def result_key(match):
    """Stable across daily rebuilds: date + the two English names as an unordered pair."""
    names = sorted([norm_name(match.get('homeEn') or match.get('home') or ''),
                    norm_name(match.get('awayEn') or match.get('away') or '')])
    return '%s|%s|%s' % (match.get('date') or '', names[0], names[1])


def main():
    no_upload = '--no-upload' in sys.argv
    data = json.load(open(SCHEDULE_FILE, encoding='utf-8'))
    matches = data.get('matches') or []
    before = json.dumps(matches, ensure_ascii=False, sort_keys=True)
    today = datetime.now(RIYADH).strftime('%Y-%m-%d')
    need_dates = sorted({str(m.get('date') or '') for m in matches
                         if m.get('date') and str(m.get('date')) <= today and m.get('status') != 'finished'})
    if len(need_dates) > MAX_DATES:
        need_dates = need_dates[-MAX_DATES:]
    print('today(riyadh):', today, 'matches:', len(matches), 'dates to fetch:', need_dates)

    events_by_date = {}
    ok_count = 0
    with ThreadPoolExecutor(max_workers=3) as pool:
        futs = {d: pool.submit(fetch_livescore, d) for d in need_dates}
        for d, f in futs.items():
            evs, ok = f.result()
            events_by_date[d] = evs if ok else []
            if ok:
                ok_count += 1
            print('  source %s: %s events (%s)' % (d, len(evs), 'ok' if ok else 'FAILED'))

    try:
        cache = json.load(open(CACHE_FILE, encoding='utf-8'))
        if not isinstance(cache, dict):
            cache = {}
    except Exception:
        cache = {}

    now_ms = int(time.time() * 1000)
    stats = {'matched': 0, 'finished': 0, 'live': 0, 'from_cache': 0}
    updated = []
    for m in matches:
        date = str(m.get('date') or '')
        key = result_key(m)
        cur_home = norm_name(m.get('home') or '')
        cur_away = norm_name(m.get('away') or '')
        res = None
        if date in events_by_date:
            ev = best_event(m, events_by_date[date])
            if ev is not None:
                stats['matched'] += 1
                st = event_status(ev)
                h, a = to_int_score(ev.get('tr1')), to_int_score(ev.get('tr2'))
                if st in ('finished', 'live') and h is not None and a is not None:
                    res = {'status': st, 'homeScore': h, 'awayScore': a}
                    prev = cache.get(key) or {}
                    if not (prev.get('status') == 'finished' and st != 'finished'):
                        cache[key] = {'date': date, 'status': st, 'homeScore': h, 'awayScore': a,
                                      'homeAr': cur_home, 'awayAr': cur_away,
                                      'source': 'livescore.com', 'updatedAt': now_ms}
        if res is None:
            cached = cache.get(key)
            if cached and cached.get('status') in ('finished', 'live') and cached.get('homeScore') is not None and cached.get('awayScore') is not None:
                h, a = int(cached['homeScore']), int(cached['awayScore'])
                ch = norm_name(cached.get('homeAr') or '')
                if ch and cur_home and ch != cur_home and ch == cur_away:
                    h, a = a, h
                res = {'status': cached['status'], 'homeScore': h, 'awayScore': a}
                stats['from_cache'] += 1
        if res is not None:
            if m.get('status') != res['status'] or str(m.get('homeScore')) != str(res['homeScore']) or str(m.get('awayScore')) != str(res['awayScore']):
                updated.append('%s | %s %s vs %s %s | %s (%s)' % (date, m.get('home'), res['homeScore'], res['awayScore'], m.get('away'), res['status'], m.get('league')))
            m['status'] = res['status']
            m['homeScore'] = res['homeScore']
            m['awayScore'] = res['awayScore']
            stats['finished' if res['status'] == 'finished' else 'live'] += 1

    after = json.dumps(matches, ensure_ascii=False, sort_keys=True)
    print('stats:', stats)
    print('changed matches:', len(updated))
    for line in updated[:60]:
        print('  UPD', line)

    if ok_count == 0:
        print('FAIL-SAFE: no source data this run; schedule.json left unchanged')
        return 0
    if before == after:
        print('no changes; schedule.json not rewritten')
        return 0

    data['matches'] = matches
    data['resultsUpdatedAt'] = now_ms
    with open(OUT_FILE, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, separators=(',', ':'))
    print('wrote %s bytes=%d' % (OUT_FILE, os.path.getsize(OUT_FILE)))

    dates = [str(v.get('date') or '') for v in cache.values() if isinstance(v, dict) and v.get('date')]
    if dates:
        base = datetime.strptime(max(dates), '%Y-%m-%d')
        cutoff = (base - timedelta(days=14)).strftime('%Y-%m-%d')
        cache = {k: v for k, v in cache.items() if str((v or {}).get('date') or '') >= cutoff}
    with open(CACHE_FILE, 'w', encoding='utf-8') as f:
        json.dump(cache, f, ensure_ascii=False, separators=(',', ':'), sort_keys=True)

    if no_upload:
        print('DRY-RUN: not uploading')
        return 0

    endpoint = os.environ['ENDPOINT']
    bucket = os.environ['B']
    common = ['aws', '--endpoint-url', endpoint, 's3', 'cp', '--only-show-errors']
    subprocess.run(common + [OUT_FILE, bucket + '/schedule.json', '--content-type', 'application/json',
                             '--cache-control', 'public, max-age=60'], check=True)
    subprocess.run(common + [CACHE_FILE, bucket + '/results_cache.json', '--content-type', 'application/json',
                             '--cache-control', 'no-store'], check=True)
    print('UPLOADED schedule.json and results_cache.json to R2')
    return 0


if __name__ == '__main__':
    sys.exit(main())
