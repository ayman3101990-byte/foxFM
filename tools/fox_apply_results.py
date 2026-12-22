import subprocess, sys, os

MAIN = 'src/main/assets/satair_web/static/js/main.8230c3b6.js'
PERF = 'src/main/assets/satair_web/static/js/fox-perf.js'

s = open(MAIN, encoding='utf-8').read()

reps = [
    ('lr=e=>{if(!e)return null;if(e.live)return"live";const t=nr(e);',
     'lr=e=>{if(!e)return null;if(e.foxStatus)return e.foxStatus;if(e.live)return"live";const t=nr(e);'),
    ('hr=e=>{const t=ir(e);if(t){const e="live"===t.st;',
     'hr=e=>{e=window.__foxWithResult?window.__foxWithResult(e):e;const t=ir(e);if(t){const e="live"===t.st;'),
    ('const fr=function(e){var t;let n=arguments.length>1&&void 0!==arguments[1]?arguments[1]:{};',
     'const fr=function(e){var t;e=window.__foxWithResult?window.__foxWithResult(e):e;let n=arguments.length>1&&void 0!==arguments[1]?arguments[1]:{};'),
    ('(0,i.useEffect)(()=>{const e=()=>{"undefined"!==typeof document&&document.hidden||h(Date.now())},t=setInterval(e,6e4);return document.addEventListener("visibilitychange",e),()=>{clearInterval(t),document.removeEventListener("visibilitychange",e)}},[]);',
     '(0,i.useEffect)(()=>{const e=()=>{"undefined"!==typeof document&&document.hidden||h(Date.now())},t=setInterval(e,6e4);return document.addEventListener("visibilitychange",e),window.addEventListener("fox-results",e),()=>{clearInterval(t),document.removeEventListener("visibilitychange",e),window.removeEventListener("fox-results",e)}},[]);'),
]

for old, new in reps:
    c = s.count(old)
    if c != 1:
        raise SystemExit('MATCH COUNT %d for %r' % (c, old[:80]))
    s = s.replace(old, new)
open(MAIN, 'w', encoding='utf-8').write(s)
print('main.js patched ok', len(s))

perf = open(PERF, encoding='utf-8').read()
if '__foxResultsInit' not in perf:
    block = open('tools/fox-perf-block.txt', encoding='utf-8').read()
    perf = perf.rstrip() + '\n' + block
    open(PERF, 'w', encoding='utf-8').write(perf)
print('fox-perf.js patched ok', len(perf))

if os.path.exists('tools/foxfm-worker.js'):
    os.makedirs('worker', exist_ok=True)
    os.replace('tools/foxfm-worker.js', 'worker/foxfm-worker.js')
    print('worker source moved to worker/foxfm-worker.js')

def git(*args):
    subprocess.run(['git'] + list(args), check=True)

git('config', 'user.email', 'bot@example.com')
git('config', 'user.name', 'fox-bot')
adds = [MAIN, PERF]
if os.path.exists('worker/foxfm-worker.js'):
    adds.append('worker/foxfm-worker.js')
git('add', *adds)
for f in ['tools/fox_probe.py', 'tools/probe_out.txt', 'tools/fox_apply_results.py', 'tools/fox-perf-block.txt']:
    if os.path.exists(f):
        git('rm', '-q', f)
git('commit', '-m', 'ربط نتائج schedule.json في واجهة satair_web (قراءة من R2)')
git('push', 'origin', 'HEAD:main')
print('PUSHED')
