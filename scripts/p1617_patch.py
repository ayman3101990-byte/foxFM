import pathlib, sys

ROOT = pathlib.Path('.')

def read(p):
    return (ROOT / p).read_text(encoding='utf-8')

def write(p, t):
    (ROOT / p).write_text(t, encoding='utf-8')

def rep(p, old, new, count=1):
    t = read(p)
    if old not in t:
        print('MISSING', p, repr(old[:140]))
        sys.exit(1)
    write(p, t.replace(old, new, count))

# 1) version bump 1.6.16 (175) -> 1.6.17 (176)
rep('build.gradle',
    '        versionCode 175\n        versionName "1.6.16"\n',
    '        versionCode 176\n        versionName "1.6.17"\n')

MJ = 'src/main/assets/satair_web/static/js/main.8230c3b6.js'

# 2) match detail page: show score (homeScore - awayScore) in place of VS for ft/live,
#    keeping the status label underneath.
rep(MJ,
    't=ir(f),n=sr(t),r=t?null:lr(f);return',
    't=ir(f)||(f&&null!=f.homeScore&&""!==f.homeScore&&null!=f.awayScore&&""!==f.awayScore?{a:f.homeScore,b:f.awayScore,st:"live"===lr(f)?"live":"ft",lb:"",mn:null}:null),n=sr(t),r=t?null:lr(f);return')

# 3) match card (list) score pill: score on top, status word beneath, same size.
#    a) ys-results branch: status same size as score
rep(MJ,
    'style:{display:"flex",flexDirection:"column",alignItems:"center",gap:"1px",padding:"3px 9px",borderRadius:"9px",lineHeight:1,background:e?"rgba(239,68,68,0.14)":"rgba(31,41,55,0.7)"',
    'style:{display:"flex",flexDirection:"column",alignItems:"center",gap:"2px",padding:"3px 9px",borderRadius:"9px",lineHeight:1.1,background:e?"rgba(239,68,68,0.14)":"rgba(31,41,55,0.7)"')
rep(MJ,
    'style:{display:"inline-flex",alignItems:"center",gap:"3px",fontSize:"0.625rem",fontWeight:700,whiteSpace:"nowrap",fontVariantNumeric:"tabular-nums",color:e?"#f87171":"#a89684"}',
    'style:{display:"inline-flex",alignItems:"center",gap:"3px",fontSize:"0.9375rem",fontWeight:700,whiteSpace:"nowrap",fontVariantNumeric:"tabular-nums",color:e?"#f87171":"#a89684"}')

#    b) live / finished branches with homeScore/awayScore from fox results
old_live_ft = (
    '"live"===n?(0,_t.jsx)("div",{className:"flex items-center justify-center bg-red-500/20 px-3 py-1.5 rounded-lg border border-red-500/50",children:(0,_t.jsxs)("div",{className:"text-red-500 font-bold animate-pulse flex items-center justify-center gap-1",style:{fontSize:"0.6875rem"},children:[(0,_t.jsx)("span",{className:"w-1.5 h-1.5 rounded-full bg-red-500"}),"\\u0645\\u0628\\u0627\\u0634\\u0631",null!=e.homeScore&&""!==e.homeScore&&null!=e.awayScore&&""!==e.awayScore?" "+e.homeScore+" - "+e.awayScore:""]})}):"ft"===n?(0,_t.jsx)("div",{"data-guess":"ft",className:"flex items-center justify-center bg-gray-800/50 px-2 py-1 rounded-lg border border-gray-700/50",children:(0,_t.jsx)("span",{className:"text-gray-400 font-bold",style:{fontSize:"0.8125rem"},children:[null!=e.homeScore&&""!==e.homeScore&&null!=e.awayScore&&""!==e.awayScore?e.homeScore+" - "+e.awayScore+" \\u00b7 ":"","\\u0627\\u0646\\u062a\\u0647\\u062a"]})}):'
)
new_live_ft = (
    'const n=lr(e),hs=null!=e.homeScore&&""!==e.homeScore&&null!=e.awayScore&&""!==e.awayScore;return"live"===n?(0,_t.jsxs)("div",{className:"flex flex-col items-center justify-center bg-red-500/20 px-3 py-1.5 rounded-lg border border-red-500/50",style:{gap:"2px",lineHeight:1.1},children:[hs?(0,_t.jsx)(tn,{a:e.homeScore,b:e.awayScore,size:"0.9375rem",color:"#f87171"}):null,(0,_t.jsxs)("div",{className:"text-red-500 font-bold animate-pulse flex items-center justify-center gap-1",style:{fontSize:"0.9375rem",whiteSpace:"nowrap"},children:[(0,_t.jsx)("span",{className:"w-1.5 h-1.5 rounded-full bg-red-500"}),"\\u0645\\u0628\\u0627\\u0634\\u0631"]})]}):"ft"===n?(0,_t.jsxs)("div",{"data-guess":"ft",className:"flex flex-col items-center justify-center bg-gray-800/50 px-2 py-1 rounded-lg border border-gray-700/50",style:{gap:"2px",lineHeight:1.1},children:[hs?(0,_t.jsx)(tn,{a:e.homeScore,b:e.awayScore,size:"0.9375rem",color:"#e8dccf"}):null,(0,_t.jsx)("span",{className:"text-gray-400 font-bold",style:{fontSize:"0.9375rem",whiteSpace:"nowrap"},children:"\\u0627\\u0646\\u062a\\u0647\\u062a"})]}):'
)
rep(MJ, 'const n=lr(e);return' + old_live_ft, new_live_ft)

print('1.6.17 patch applied')
