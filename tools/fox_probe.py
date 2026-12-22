import io, re, subprocess
p='src/main/assets/satair_web/static/js/main.8230c3b6.js'
s=open(p,encoding='utf-8',errors='replace').read()
out=[]
out.append('LEN %d' % len(s))
def show(term, before=400, after=900, maxn=6):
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
for t in ['matchDays','firestore.googleapis.com','homeScore','awayScore','انتهت','مباشر','team1','team2','ysMatchId','displayName','matchDate','lr=','const lr','function lr']:
    show(t)
out.append('\n=== URL patterns ===')
for m in sorted(set(re.findall(r'https?://[^\"\'\\ ]{5,120}', s)))[:80]:
    out.append(m)
open('tools/probe_out.txt','w',encoding='utf-8').write('\n'.join(out))
subprocess.run(['git','config','user.email','bot@example.com'],check=True)
subprocess.run(['git','config','user.name','fox-bot'],check=True)
subprocess.run(['git','add','tools/probe_out.txt'],check=True)
subprocess.run(['git','commit','-m','probe output'],check=True)
subprocess.run(['git','push'],check=True)
