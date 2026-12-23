/* Fox FM helpers for satair_web: fast logo loading from cache + theme colour guard. */
(function () {
  'use strict';
  if (window.__foxPerf) return;
  window.__foxPerf = true;

  var EAGER_BUDGET = 18;
  var eagerCount = 0;
  var CACHE_NAME = 'fox-logos-v1';
  var memCache = {};
  var cacheReady = null;
  try {
    if ('caches' in window && window.caches && window.fetch) {
      cacheReady = caches.open(CACHE_NAME);
      cacheReady.catch(function () { cacheReady = null; });
    }
  } catch (e) { cacheReady = null; }

  function isRemote(u) { return /^https?:\/\//i.test(String(u)); }
  function absUrl(u) { try { return new URL(u, document.baseURI).href; } catch (e) { return String(u); } }

  /* Store each logo once on the device; the next open reads it from the cache. */
  function remember(remote) {
    if (!cacheReady || !isRemote(remote)) return;
    cacheReady.then(function (c) {
      return c.match(remote).then(function (hit) {
        if (hit) return null;
        return fetch(remote, { mode: 'cors', credentials: 'omit' }).then(function (r) {
          if (r && (r.ok || r.type === 'opaque')) return c.put(remote, r.clone());
          return null;
        });
      });
    }).catch(function () { });
  }

  /* Patch img.src: cache first, network as fallback. */
  try {
    var proto = HTMLImageElement.prototype;
    var desc = Object.getOwnPropertyDescriptor(proto, 'src');
    if (desc && desc.set && desc.get) {
      Object.defineProperty(proto, 'src', {
        configurable: true,
        enumerable: desc.enumerable,
        get: function () { return desc.get.call(this); },
        set: function (v) {
          var self = this;
          var val = String(v);
          if (!isRemote(val)) { self.__foxBusy = null; return desc.set.call(self, val); }
          var url = absUrl(val);
          if (memCache[url]) { self.__foxBusy = null; return desc.set.call(self, memCache[url]); }
          if (!cacheReady) { desc.set.call(self, val); remember(url); return; }
          if (self.__foxBusy === url) return;
          self.__foxBusy = url;
          cacheReady.then(function (c) { return c.match(url); }).then(function (hit) {
            if (hit) {
              return hit.blob().then(function (b) {
                var obj = URL.createObjectURL(b);
                memCache[url] = obj;
                self.__foxBusy = null;
                desc.set.call(self, obj);
              });
            }
            self.__foxBusy = null;
            desc.set.call(self, val);
            remember(url);
          }).catch(function () {
            self.__foxBusy = null;
            desc.set.call(self, val);
          });
        }
      });
    }
  } catch (e) { }

  /* Eager + async decode for what is on screen, lazy for the rest, placeholder while loading. */
  function markReady(img) {
    img.classList.remove('fox-img-pending');
    img.classList.add('fox-img-ready');
  }

  function optimizeImage(img) {
    if (!img || img.tagName !== 'IMG') return;
    var first = !img.__foxOpt;
    img.__foxOpt = true;
    try {
      if (!img.getAttribute('decoding')) img.setAttribute('decoding', 'async');
      if (first) {
        if (eagerCount < EAGER_BUDGET) {
          eagerCount++;
          img.setAttribute('loading', 'eager');
          if (eagerCount <= 6) { try { img.setAttribute('fetchpriority', 'high'); } catch (e2) { } }
        } else if (!img.getAttribute('loading')) {
          img.setAttribute('loading', 'lazy');
        }
        img.addEventListener('load', function () { markReady(img); }, { once: true });
        img.addEventListener('error', function () { img.classList.remove('fox-img-pending'); img.classList.add('fox-img-error'); }, { once: true });
      }
      if (img.complete && img.naturalWidth > 0) { markReady(img); return; }
      if (!img.classList.contains('fox-img-ready')) img.classList.add('fox-img-pending');
    } catch (e3) { }
  }

  var io = null;
  if ('IntersectionObserver' in window) {
    try {
      io = new IntersectionObserver(function (entries) {
        for (var i = 0; i < entries.length; i++) {
          if (entries[i].isIntersecting) {
            var img = entries[i].target;
            io.unobserve(img);
            if (img.getAttribute && img.getAttribute('loading') === 'lazy') img.setAttribute('loading', 'eager');
          }
        }
      }, { rootMargin: '350px 0px' });
    } catch (e4) { io = null; }
  }
  function watch(img) { if (io) { try { io.observe(img); } catch (e5) { } } }

  /* Inline colour guard: any element coloured purple / red / gold by a style prop
     becomes Fox orange; images and svg artwork are skipped. */
  var COLOR_PROPS = ['color', 'backgroundColor', 'borderTopColor', 'borderRightColor', 'borderBottomColor', 'borderLeftColor', 'borderColor', 'outlineColor', 'fill', 'stroke', 'textDecorationColor'];

  function rgbToHsl(r, g, b, a) {
    var mx = Math.max(r, g, b), mn = Math.min(r, g, b);
    var h = 0, s = 0, l = (mx + mn) / 2;
    if (mx !== mn) {
      var dlt = mx - mn;
      s = l > 0.5 ? dlt / (2 - mx - mn) : dlt / (mx + mn);
      if (mx === r) h = (g - b) / dlt + (g < b ? 6 : 0);
      else if (mx === g) h = (b - r) / dlt + 2;
      else h = (r - g) / dlt + 4;
      h *= 60;
    }
    return { h: h, s: s, l: l, a: a };
  }

  function parseColor(str) {
    if (!str) return null;
    var s = String(str).trim().toLowerCase();
    var m;
    if (s === 'transparent' || s === 'none' || s === 'currentcolor' || s === 'inherit' || s === 'initial') return null;
    if ((m = /^rgba?\(([^)]+)\)$/.exec(s))) {
      var p = m[1].split(/[\s,\/]+/).filter(function (x) { return x.length; });
      if (p.length < 3) return null;
      var r = parseFloat(p[0]) / 255, g = parseFloat(p[1]) / 255, b = parseFloat(p[2]) / 255;
      var a = p.length > 3 ? parseFloat(p[3]) : 1;
      if (isNaN(r) || isNaN(g) || isNaN(b)) return null;
      return rgbToHsl(r, g, b, a);
    }
    if ((m = /^hsla?\(([^)]+)\)$/.exec(s))) {
      var q = m[1].split(/[\s,\/]+/).filter(function (x) { return x.length; });
      if (q.length < 3) return null;
      var h = parseFloat(q[0]), sat = parseFloat(q[1]) / 100, li = parseFloat(q[2]) / 100;
      var al = q.length > 3 ? parseFloat(q[3]) : 1;
      if (isNaN(h) || isNaN(sat) || isNaN(li)) return null;
      return { h: h, s: sat, l: li, a: al };
    }
    if ((m = /^#([0-9a-f]{3,8})$/.exec(s))) {
      var hex = m[1];
      if (hex.length === 3 || hex.length === 4) hex = hex.split('').map(function (c) { return c + c; }).join('');
      if (hex.length === 6 || hex.length === 8) {
        var R = parseInt(hex.slice(0, 2), 16) / 255, G = parseInt(hex.slice(2, 4), 16) / 255, B = parseInt(hex.slice(4, 6), 16) / 255;
        var A = hex.length === 8 ? parseInt(hex.slice(6, 8), 16) / 255 : 1;
        if (isNaN(R) || isNaN(G) || isNaN(B)) return null;
        return rgbToHsl(R, G, B, A);
      }
    }
    return null;
  }

  function isForeignHue(h) {
    h = ((h % 360) + 360) % 360;
    return (h >= 245 && h <= 335) || h >= 340 || h <= 14 || (h >= 36 && h <= 64);
  }

  function kebab(k) { return k.replace(/[A-Z]/g, function (c) { return '-' + c.toLowerCase(); }); }

  function normalizeInline(el) {
    if (!el || el.nodeType !== 1 || !el.style) return;
    var tag = el.tagName;
    if (tag === 'IMG' || tag === 'SVG' || tag === 'CANVAS' || tag === 'VIDEO' || tag === 'IFRAME') return;
    if (el.closest && el.closest('svg')) return;
    for (var i = 0; i < COLOR_PROPS.length; i++) {
      var k = COLOR_PROPS[i];
      var v = null;
      try { v = el.style[k]; } catch (e6) { v = null; }
      if (!v) continue;
      var c = parseColor(v);
      if (!c || c.s < 0.2 || c.l < 0.08 || c.l > 0.95) continue;
      if (!isForeignHue(c.h)) continue;
      var sat = Math.min(1, Math.max(0.78, c.s));
      el.style.setProperty(kebab(k), 'hsla(24,' + Math.round(sat * 100) + '%,' + Math.round(c.l * 100) + '%,' + (c.a === undefined ? 1 : c.a) + ')', 'important');
    }
  }

  function scan(node) {
    if (!node || node.nodeType !== 1) return;
    var tag = node.tagName;
    if (tag === 'IMG') { optimizeImage(node); watch(node); return; }
    if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'LINK') return;
    if (node.hasAttribute && node.hasAttribute('style')) normalizeInline(node);
    var imgs = node.querySelectorAll ? node.querySelectorAll('img') : [];
    for (var i = 0; i < imgs.length; i++) { optimizeImage(imgs[i]); watch(imgs[i]); }
    var styled = node.querySelectorAll ? node.querySelectorAll('[style]') : [];
    for (var j = 0; j < styled.length; j++) normalizeInline(styled[j]);
  }

  function start() {
    try {
      if (document.body) scan(document.body);
      var mo = new MutationObserver(function (muts) {
        for (var i = 0; i < muts.length; i++) {
          var m = muts[i];
          if (m.type === 'childList') {
            for (var j = 0; j < m.addedNodes.length; j++) scan(m.addedNodes[j]);
          } else if (m.type === 'attributes') {
            var t = m.target;
            if (!t || t.nodeType !== 1) continue;
            if (t.tagName === 'IMG') {
              optimizeImage(t); watch(t);
              if (t.__foxOpt && !t.classList.contains('fox-img-ready')) t.classList.add('fox-img-pending');
            } else if (t.hasAttribute && t.hasAttribute('style')) {
              normalizeInline(t);
            }
          }
        }
      });
      mo.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['src', 'style'] });
    } catch (e7) { }
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();

/* Fox FM: match results + live/finished status from R2 schedule.json (schedule_results_update / Worker foxfm). */
(function () {
  'use strict';
  if (window.__foxResultsInit) return;
  window.__foxResultsInit = true;

  var SCHEDULE_URL = 'https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json';
  var CACHE_KEY = 'fox_results_cache_v3';
  var TTL = 60000;
  var rows = [];
  var memo = {};

  var STOP = { 'نادي': 1, 'فريق': 1, 'fc': 1, 'cf': 1, 'club': 1, 'sc': 1, 'the': 1, 'of': 1, 'de': 1 };
  var SUFFIX = ['سبور', 'سبورتيف', 'سبورت', 'كلوب', 'sport', 'sports', 'spor', 'fk', 'sk'];
  var ALIAS = {
    'مانشستر': ['manchester'], 'يونايتد': ['united'], 'يوفي': ['juventus'], 'يوفنتوس': ['juventus'],
    'بايرن': ['bayern'], 'دورتموند': ['dortmund'], 'ليفربول': ['liverpool'], 'ريال': ['real'],
    'برشلونة': ['barcelona'], 'بارسا': ['barcelona'], 'اتلتيكو': ['atletico'], 'اتليتكو': ['atletico']
  };

  function norm(s) {
    return String(s || '')
      .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
      .replace(/[أإآٱ]/g, 'ا')
      .replace(/ؤ/g, 'و')
      .replace(/ئ/g, 'ي')
      .replace(/ة/g, 'ه')
      .replace(/ى/g, 'ي')
      .replace(/گ/g, 'ك')
      .replace(/پ/g, 'ب')
      .replace(/چ/g, 'ج')
      .replace(/ژ/g, 'ز')
      .replace(/ڤ/g, 'ف')
      .toLowerCase()
      .replace(/[^a-z0-9\u0600-\u06FF]+/g, ' ')
      .trim();
  }

  function tokens(name) {
    var raw = norm(name).split(' ');
    var out = [];
    for (var i = 0; i < raw.length; i++) {
      var t = raw[i];
      if (!t) continue;
      if (STOP[t]) continue;
      if (t.length > 2 && t.indexOf('ال') === 0) t = t.slice(2);
      if (t && !STOP[t]) out.push(t);
    }
    if (out.length > 1) {
      var kept = [];
      for (var j = 0; j < out.length; j++) if (SUFFIX.indexOf(out[j]) < 0) kept.push(out[j]);
      if (kept.length) out = kept;
    }
    return out.length ? out : raw.filter(Boolean);
  }

  function tokMatch(a, b) {
    if (a === b) return true;
    if (a.length >= 4 && b.indexOf(a) === 0) return true;
    if (b.length >= 4 && a.indexOf(b) === 0) return true;
    if (a.length >= 5 && b.indexOf(a) >= 0) return true;
    if (b.length >= 5 && a.indexOf(b) >= 0) return true;
    var la = ALIAS[a] || [], lb = ALIAS[b] || [];
    for (var i = 0; i < la.length; i++) if (la[i] === b) return true;
    for (var j = 0; j < lb.length; j++) if (lb[j] === a) return true;
    return false;
  }

  function sim(a, b) {
    var ta = tokens(a), tb = tokens(b);
    if (!ta.length || !tb.length) return 0;
    var sh = ta.length <= tb.length ? ta : tb;
    var lg = ta.length <= tb.length ? tb : ta;
    var n = 0;
    for (var i = 0; i < sh.length; i++) {
      for (var j = 0; j < lg.length; j++) {
        if (tokMatch(sh[i], lg[j])) { n++; break; }
      }
    }
    return n / sh.length;
  }

  /* English first (homeEn/awayEn), Arabic fallback. */
  function pairScore(tAr, tEn, rAr, rEn) {
    var ar = (tAr && rAr) ? sim(tAr, rAr) : 0;
    var en = (tEn && rEn) ? sim(tEn, rEn) : 0;
    return en >= ar ? en : ar;
  }

  /* matchDays time is 12h Arabic (ص/م) or 24h; an early hour with no marker is ambiguous. */
  function toMinCard(s) {
    var t = String(s || '').replace(/\s+/g, ' ').trim();
    var m = t.match(/(\d{1,2}):(\d{2})/);
    if (!m) return [];
    var h = parseInt(m[1], 10), mi = parseInt(m[2], 10);
    var pm = t.indexOf('م') >= 0 || /PM/i.test(t);
    var am = t.indexOf('ص') >= 0 || /AM/i.test(t);
    if (pm) { if (h < 12) h += 12; return [h * 60 + mi]; }
    if (am) { if (h === 12) h = 0; return [h * 60 + mi]; }
    if (h >= 1 && h <= 11) return [h * 60 + mi, (h + 12) * 60 + mi];
    return [h * 60 + mi];
  }

  /* schedule.json time is 24h HH:MM. */
  function toMin24(s) {
    var m = String(s || '').match(/(\d{1,2}):(\d{2})/);
    return m ? parseInt(m[1], 10) * 60 + parseInt(m[2], 10) : null;
  }

  function matchFor(m) {
    if (!m || !m.date || !rows.length) return null;
    var md = String(m.date), mts = toMinCard(m.time);
    var t1 = m.team1 || '', t2 = m.team2 || '';
    var e1 = m.team1En || m.homeEn || '', e2 = m.team2En || m.awayEn || '';
    var lg = m.league || '';
    var TH = 0.45;
    var best = null, bestScore = 0;
    for (var i = 0; i < rows.length; i++) {
      var r = rows[i];
      if (String(r.d) !== md) continue;
      var rt = toMin24(r.t);
      var diff = 0;
      if (mts.length && rt !== null) {
        diff = 99999;
        for (var q = 0; q < mts.length; q++) {
          var dd = Math.abs(mts[q] - rt);
          if (dd < diff) diff = dd;
        }
        if (diff > 90) continue;
      }
      var a1 = pairScore(t1, e1, r.h, r.he), a2 = pairScore(t2, e2, r.a, r.ae);
      var b1 = pairScore(t1, e1, r.a, r.ae), b2 = pairScore(t2, e2, r.h, r.he);
      var orient = -1;
      if (a1 >= TH && a2 >= TH && (a1 + a2) >= (b1 + b2)) orient = Math.min(a1, a2);
      else if (b1 >= TH && b2 >= TH) orient = Math.min(b1, b2);
      else if (a1 >= TH && a2 >= TH) orient = Math.min(a1, a2);
      if (orient < 0) continue;
      var score = orient - diff * 0.001;
      if (lg && r.l) {
        var ls = sim(lg, r.l);
        if (ls > 0.5) score += ls * 0.05;
      }
      if (score > bestScore) { best = r; bestScore = score; }
    }
    if (!best) return null;
    var hs = best.hs, as = best.as;
    var x1 = pairScore(t1, e1, best.h, best.he), x2 = pairScore(t2, e2, best.a, best.ae);
    var y1 = pairScore(t1, e1, best.a, best.ae), y2 = pairScore(t2, e2, best.h, best.he);
    var swapped = (y1 + y2) > (x1 + x2);
    if (swapped) { var tmp = hs; hs = as; as = tmp; }
    var st = best.st === 'live' ? 'live' : (best.st === 'finished' ? 'ft' : null);
    return {
      status: st, homeScore: hs, awayScore: as,
      homeEn: swapped ? best.ae : best.he, awayEn: swapped ? best.he : best.ae,
      leagueEn: best.le || ''
    };
  }

  function foxEn() { try { return localStorage.getItem('lang') === 'en'; } catch (e) { return false; } }
  function foxEnSwap(m) {
    if (!foxEn() || !m || typeof m !== 'object') return m;
    var h = m.homeEn || m.team1En || m.foxHomeEn || '';
    var a = m.awayEn || m.team2En || m.foxAwayEn || '';
    var l = m.leagueEn || m.foxLeagueEn || '';
    var T = window.__foxEnText || null;
    if (T) {
      if (!h && m.team1) { var th = T(m.team1); if (th && th !== m.team1) h = th; }
      if (!a && m.team2) { var ta = T(m.team2); if (ta && ta !== m.team2) a = ta; }
      if (!l && m.league) { var tl = T(m.league); if (tl && tl !== m.league) l = tl; }
    }
    if (!h && !a && !l) return m;
    var out = {};
    for (var k in m) { if (Object.prototype.hasOwnProperty.call(m, k)) out[k] = m[k]; }
    if (h) out.team1 = h;
    if (a) out.team2 = a;
    if (l) out.league = l;
    return out;
  }

  window.__foxWithResult = function (m) {
    if (!m || typeof m !== 'object') return m;
    m = foxEnSwap(m);
    if (!rows.length) return m;
    var key = String(m.date || '') + '|' + String(m.team1 || '') + '|' + String(m.team2 || '') + '|' + String(m.time || '');
    var r;
    if (Object.prototype.hasOwnProperty.call(memo, key)) r = memo[key];
    else { r = matchFor(m); memo[key] = r; }
    if (!r) return m;
    var out = {};
    for (var k in m) { if (Object.prototype.hasOwnProperty.call(m, k)) out[k] = m[k]; }
    if (r.status) out.foxStatus = r.status;
    if (r.homeScore !== null && r.homeScore !== undefined && r.homeScore !== '' && r.awayScore !== null && r.awayScore !== undefined && r.awayScore !== '') {
      out.homeScore = r.homeScore;
      out.awayScore = r.awayScore;
    }
    if (r.homeEn) out.foxHomeEn = r.homeEn;
    if (r.awayEn) out.foxAwayEn = r.awayEn;
    if (r.leagueEn) out.foxLeagueEn = r.leagueEn;
    if (foxEn()) {
      if (r.homeEn) out.team1 = r.homeEn;
      if (r.awayEn) out.team2 = r.awayEn;
      if (r.leagueEn) out.league = r.leagueEn;
    }
    return out;
  };

  function mapRow(m) {
    return { d: m.date, t: m.time || '', h: m.home || '', a: m.away || '', he: m.homeEn || '', ae: m.awayEn || '', l: m.league || '', le: m.leagueEn || '', hs: m.homeScore, as: m.awayScore, st: m.status };
  }
  function valid(m) {
    return m && m.date &&
      (m.status === 'finished' || m.status === 'live') &&
      m.homeScore !== null && m.homeScore !== undefined && m.homeScore !== '' &&
      m.awayScore !== null && m.awayScore !== undefined && m.awayScore !== '';
  }

  function setRows(list) {
    rows = [];
    var allRows = [];
    for (var i = 0; i < (list || []).length; i++) {
      var m = list[i];
      if (!m || !m.date) continue;
      var mr = mapRow(m);
      allRows.push(mr);
      if (!valid(m)) continue;
      rows.push(mr);
    }
    memo = {};
    try { if (window.__foxSetEnDict) window.__foxSetEnDict(allRows); } catch (e) { }
    try { window.dispatchEvent(new Event('fox-results')); } catch (e) { }
  }

  function load() {
    try {
      var raw = localStorage.getItem(CACHE_KEY);
      if (raw) {
        var c = JSON.parse(raw);
        if (c && c.t && (Date.now() - c.t) < TTL && Array.isArray(c.m)) { setRows(c.m); return; }
      }
    } catch (e) { }
    try {
      fetch(SCHEDULE_URL, { mode: 'cors', credentials: 'omit' })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (d) {
          if (!d || !Array.isArray(d.matches)) return;
          var list = [];
          for (var i = 0; i < d.matches.length; i++) {
            var m = d.matches[i];
            if (!m || !m.date) continue;
            list.push({ date: m.date, time: m.time || '', home: m.home || '', away: m.away || '', homeEn: m.homeEn || '', awayEn: m.awayEn || '', league: m.league || '', leagueEn: m.leagueEn || '', homeScore: m.homeScore, awayScore: m.awayScore, status: m.status });
          }
          try { localStorage.setItem(CACHE_KEY, JSON.stringify({ t: Date.now(), m: list })); } catch (e) { }
          setRows(list);
        })
        .catch(function () { });
    } catch (e) { }
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', load);
  else load();
})();

/* Fox FM: when the app language is English, show English team and league names in the guide. */
(function () {
  'use strict';
  if (window.__foxEnNames) return;
  window.__foxEnNames = true;
  var dict = {};
  function en() { try { return localStorage.getItem('lang') === 'en'; } catch (e) { return false; } }
  function keyOf(s) { return String(s == null ? '' : s).replace(/\s+/g, ' ').trim(); }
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
    var lead = (txt.match(/^\s*/) || [''])[0];
    var trail = (txt.match(/\s*$/) || [''])[0];
    if (Object.prototype.hasOwnProperty.call(dict, k)) return lead + dict[k] + trail;
    if (/^\u0627\u0644\u062f\u0648\u0631(\s|$)/.test(k)) return lead + k.replace(/^\u0627\u0644\u062f\u0648\u0631/, 'Round') + trail;
    if (/^\u0627\u0644\u062c\u0648\u0644\u0629(\s|$)/.test(k)) return lead + k.replace(/^\u0627\u0644\u062c\u0648\u0644\u0629/, 'Matchday') + trail;
    return null;
  }
  window.__foxEnText = function (s) { var t = swap(String(s == null ? '' : s)); return t === null ? s : t; };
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

/* Fox FM: never hide competitions + remove the 3-dot hide menu from league headers. */
(function () {
  'use strict';
  if (window.__foxNoHideComps) return;
  window.__foxNoHideComps = true;
  try { localStorage.setItem('hiddenComps', '[]'); } catch (e) { }
  function strip() {
    try {
      var btns = document.querySelectorAll('div.relative > button.p-1');
      for (var i = 0; i < btns.length; i++) {
        var b = btns[i], svg = b.querySelector('svg');
        if (!svg || svg.querySelectorAll('circle').length !== 3) continue;
        var p = b.parentElement;
        if (p && p.parentElement) p.parentElement.removeChild(p);
      }
    } catch (e) { }
  }
  function start() {
    strip();
    try { new MutationObserver(strip).observe(document.body, { childList: true, subtree: true }); } catch (e) { }
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
