import subprocess
p='src/main/assets/satair_web/static/js/main.8230c3b6.js'
s=open(p,encoding='utf-8',errors='replace').read()
out=[]
out.append('=== REGION 554000-560800 ===')
out.append(s[554000:560800])
out.append('\n=== REGION 560800-563200 ===')
out.append(s[560800:563200])
def show(term, before=600, after=1600, maxn=4):
    out.append('\n=== TERM %r ===' % term)
    idx=0; n=0
    while True:
        i=s.find(term, idx)
        if i<0: break
        n+=1
        if n<=maxn:
            out.append('--- pos %d ---' % i)
            out.append(s[max(0,i-before):i+after])
        idx=i+len(term)
    out.append('TOTAL %d' % n)
for t in ['data-guess', 'match-card', 'ستبدأ', 'rr(', 'function rr', 'nr=', 'd=new Date', 'Date.now()']:
    show(t)
open('tools/probe_out.txt','w',encoding='utf-8').write('\n'.join(out))
subprocess.run(['git','config','user.email','bot@example.com'],check=True)
subprocess.run(['git','config','user.name','fox-bot'],check=True)
subprocess.run(['git','add','tools/probe_out.txt'],check=True)
subprocess.run(['git','commit','-m','probe output 2'],check=True)
subprocess.run(['git','push'],check=True)
