import pathlib, re, sys

ROOT = pathlib.Path('.')


def read(p):
    return (ROOT / p).read_text(encoding='utf-8')


def write(p, t):
    (ROOT / p).write_text(t, encoding='utf-8')


def rep_if(p, marker, old, new, count=1):
    if marker in read(p):
        return
    rep(p, old, new, count)


def rep(p, old, new, count=1):
    t = read(p)
    if new in t:
        return
    if old not in t:
        print('MISSING', p, repr(old[:120]))
        sys.exit(1)
    write(p, t.replace(old, new, count))


MA = 'src/main/java/cc/vulpfm/app/MainActivity.java'
MT = 'src/main/java/cc/vulpfm/app/MangoTab.java'
PS = 'src/main/java/cc/vulpfm/app/PlayerService.java'
FP = 'src/main/assets/satair_web/static/js/fox-perf.js'

# ---------------- 6) fox-perf.js: English names when the app language is EN ----------------
rep(FP,
    "  window.__foxWithResult = function (m) {\n"
    "    if (!m || typeof m !== 'object' || !rows.length) return m;\n",
    "  function foxEn() { try { return localStorage.getItem('lang') === 'en'; } catch (e) { return false; } }\n"
    "  function foxEnSwap(m) {\n"
    "    if (!foxEn() || !m || typeof m !== 'object') return m;\n"
    "    var h = m.homeEn || m.team1En || m.foxHomeEn || '';\n"
    "    var a = m.awayEn || m.team2En || m.foxAwayEn || '';\n"
    "    var l = m.leagueEn || m.foxLeagueEn || '';\n"
    "    if (!h && !a && !l) return m;\n"
    "    var out = {};\n"
    "    for (var k in m) { if (Object.prototype.hasOwnProperty.call(m, k)) out[k] = m[k]; }\n"
    "    if (h) out.team1 = h;\n"
    "    if (a) out.team2 = a;\n"
    "    if (l) out.league = l;\n"
    "    return out;\n"
    "  }\n\n"
    "  window.__foxWithResult = function (m) {\n"
    "    if (!m || typeof m !== 'object') return m;\n"
    "    m = foxEnSwap(m);\n"
    "    if (!rows.length) return m;\n")
rep(FP,
    "    if (r.homeEn) out.foxHomeEn = r.homeEn;\n"
    "    if (r.awayEn) out.foxAwayEn = r.awayEn;\n"
    "    if (r.leagueEn) out.foxLeagueEn = r.leagueEn;\n"
    "    return out;\n",
    "    if (r.homeEn) out.foxHomeEn = r.homeEn;\n"
    "    if (r.awayEn) out.foxAwayEn = r.awayEn;\n"
    "    if (r.leagueEn) out.foxLeagueEn = r.leagueEn;\n"
    "    if (foxEn()) {\n"
    "      if (r.homeEn) out.team1 = r.homeEn;\n"
    "      if (r.awayEn) out.team2 = r.awayEn;\n"
    "      if (r.leagueEn) out.league = r.leagueEn;\n"
    "    }\n"
    "    return out;\n")
rep(FP,
    "    memo = {};\n"
    "    try { window.dispatchEvent(new Event('fox-results')); } catch (e) { }\n",
    "    memo = {};\n"
    "    try { if (window.__foxSetEnDict) window.__foxSetEnDict(rows); } catch (e) { }\n"
    "    try { window.dispatchEvent(new Event('fox-results')); } catch (e) { }\n")

EN_BLOCK = '''
/* Fox FM: when the app language is English, show English team and league names in the guide. */
(function () {
  'use strict';
  if (window.__foxEnNames) return;
  window.__foxEnNames = true;
  var dict = {};
  function en() { try { return localStorage.getItem('lang') === 'en'; } catch (e) { return false; } }
  function keyOf(s) { return String(s == null ? '' : s).replace(/\\s+/g, ' ').trim(); }
  window.__foxSetEnDict = function (list) {
    var d = {};
    for (var i = 0; i < (list || []).length; i++) {
      var r = list[i];
      if (r.h && r.he) d[keyOf(r.h)] = r.he;
      if (r.a && r.ae) d[keyOf(r.a)] = r.ae;
      if (r.l && r.le) d[keyOf(r.l)] = r.le;
    }
    dict = d;
  };
  function swap(txt) {
    var k = keyOf(txt);
    if (!k) return null;
    if (!Object.prototype.hasOwnProperty.call(dict, k)) return null;
    var lead = (txt.match(/^\\s*/) || [''])[0];
    var trail = (txt.match(/\\s*$/) || [''])[0];
    return lead + dict[k] + trail;
  }
  function walk(node) {
    if (!node) return;
    if (node.nodeType === 3) {
      var t = swap(node.nodeValue || '');
      if (t !== null && t !== node.nodeValue) node.nodeValue = t;
      return;
    }
    if (node.nodeType !== 1) return;
    var tag = node.tagName;
    if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'TEXTAREA') return;
    for (var c = node.firstChild; c; c = c.nextSibling) walk(c);
  }
  function pass() {
    if (!en()) return;
    var n = 0;
    for (var k in dict) { if (Object.prototype.hasOwnProperty.call(dict, k)) { n++; break; } }
    if (!n) return;
    try { walk(document.body); } catch (e) { }
  }
  var timer = null;
  function schedule() {
    if (timer) return;
    timer = setTimeout(function () { timer = null; pass(); }, 120);
  }
  function start() {
    pass();
    try {
      var mo = new MutationObserver(function (muts) {
        for (var i = 0; i < muts.length; i++) { schedule(); return; }
      });
      mo.observe(document.body, { childList: true, subtree: true, characterData: true });
    } catch (e2) { }
    window.addEventListener('fox-results', schedule);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
'''
fp = read(FP)
if '__foxEnNames' not in fp:
    write(FP, fp + EN_BLOCK)

print('1.6.16 part 3 applied')
