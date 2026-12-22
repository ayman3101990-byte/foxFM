#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Fox FM repo maintenance patch tool, run inside GitHub Actions."""
import os, re, sys, glob, json, subprocess

JAVA = 'src/main/java/cc/vulpfm/app/MainActivity.java'
PS = 'src/main/java/cc/vulpfm/app/PlayerService.java'
WEB = 'src/main/assets/satair_web'


def read(p):
    with open(p, 'r', encoding='utf-8', errors='replace') as f:
        return f.read()


def write(p, s):
    d = os.path.dirname(p)
    if d and not os.path.isdir(d):
        os.makedirs(d, exist_ok=True)
    with open(p, 'w', encoding='utf-8', newline='\n') as f:
        f.write(s)


FOX_THEME_CSS = r'''/* Fox FM theme unification for satair_web (loaded after main.846da518.css).
   Leftover purple / red / amber / yellow accents (competition and round badges,
   count chips, live chips, coloured icons) become the Fox orange theme in dark
   and light. Team / competition / channel logos (img elements) are untouched. */

/* ---- solid fills ---- */
.bg-purple-500,.bg-violet-500,.bg-fuchsia-500,.bg-pink-500,.bg-rose-500,.bg-red-500,.bg-amber-500,.bg-yellow-500{background-color:#ff6a00!important}
.bg-purple-600,.bg-red-600,.bg-amber-600,.bg-yellow-600,.bg-rose-600,.bg-pink-600{background-color:#e85d00!important}

/* ---- translucent tints ---- */
.bg-purple-500\/5,.bg-red-500\/5,.bg-amber-500\/5,.bg-yellow-500\/5{background-color:rgba(255,106,0,.06)!important}
.bg-purple-500\/10,.bg-red-500\/10,.bg-amber-500\/10,.bg-yellow-500\/10,.bg-indigo-500\/10{background-color:rgba(255,106,0,.10)!important}
.bg-purple-500\/15,.bg-purple-600\/15,.bg-red-500\/15,.bg-red-600\/15,.bg-amber-500\/15,.bg-yellow-500\/15,.bg-yellow-600\/15,.bg-indigo-500\/15{background-color:rgba(255,106,0,.15)!important}
.bg-purple-500\/20,.bg-purple-600\/20,.bg-red-500\/20,.bg-red-600\/20,.bg-amber-500\/20,.bg-yellow-500\/20,.bg-yellow-600\/20{background-color:rgba(255,106,0,.20)!important}
.bg-red-500\/80,.bg-red-500\/90{background-color:rgba(232,93,0,.80)!important}
.bg-red-900\/40{background-color:rgba(232,93,0,.30)!important}

/* ---- borders ---- */
.border-purple-500,.border-indigo-500,.border-red-500,.border-red-600,.border-amber-500,.border-yellow-500{--tw-border-opacity:1;border-color:#ff6a00!important}
.border-purple-500\/20,.border-red-500\/20,.border-amber-500\/20,.border-yellow-500\/20{--tw-border-opacity:1;border-color:rgba(255,106,0,.20)!important}
.border-purple-500\/25,.border-indigo-500\/25,.border-red-500\/25,.border-amber-500\/25,.border-yellow-500\/25{border-color:rgba(255,106,0,.28)!important}
.border-red-500\/30,.border-amber-500\/30,.border-yellow-500\/30,.border-red-600\/30,.border-yellow-600\/30{border-color:rgba(255,106,0,.30)!important}
.border-red-500\/40,.border-yellow-500\/40,.border-red-800\/40,.border-yellow-700\/40{border-color:rgba(255,106,0,.40)!important}
.border-red-500\/50{border-color:rgba(255,106,0,.50)!important}

/* ---- text (dark theme) ---- */
.text-purple-300,.text-purple-400,.text-red-300,.text-red-400,.text-amber-300,.text-amber-400,.text-yellow-300,.text-yellow-400{color:#ff9a4d!important}
.text-red-500,.text-amber-500,.text-yellow-500{color:#ff8a33!important}
.text-yellow-500\/40{color:rgba(255,138,51,.40)!important}
.text-yellow-500\/60{color:rgba(255,138,51,.60)!important}
.text-red-400\/70{color:rgba(255,154,77,.70)!important}

/* ---- text (light theme: keep readable on the light background) ---- */
[data-theme=light] .text-purple-300,[data-theme=light] .text-purple-400,[data-theme=light] .text-red-300,[data-theme=light] .text-red-400,[data-theme=light] .text-amber-300,[data-theme=light] .text-amber-400,[data-theme=light] .text-yellow-300,[data-theme=light] .text-yellow-400{color:#c24a00!important}
[data-theme=light] .text-red-500,[data-theme=light] .text-amber-500,[data-theme=light] .text-yellow-500{color:#d95700!important}
[data-theme=light] .text-yellow-500\/40{color:rgba(194,74,0,.50)!important}
[data-theme=light] .text-yellow-500\/60{color:rgba(194,74,0,.70)!important}
[data-theme=light] .text-red-400\/70{color:rgba(194,74,0,.70)!important}

/* ---- gradient stops (round / tier badges) ---- */
.from-purple-500,.from-purple-600,.from-red-500,.from-red-600,.from-amber-500,.from-amber-600,.from-yellow-500,.from-yellow-600,.from-orange-600{--tw-gradient-from:#ff6a00 var(--tw-gradient-from-position)!important;--tw-gradient-stops:var(--tw-gradient-from),var(--tw-gradient-to)!important}
.to-purple-500,.to-purple-600,.to-red-500,.to-red-600,.to-amber-500,.to-amber-600,.to-yellow-700,.to-yellow-800,.to-orange-800{--tw-gradient-to:#c94e00 var(--tw-gradient-to-position)!important;--tw-gradient-stops:var(--tw-gradient-from),var(--tw-gradient-to)!important}
.to-red-900\/20{--tw-gradient-to:rgba(232,93,0,.20) var(--tw-gradient-to-position)!important;--tw-gradient-stops:var(--tw-gradient-from),var(--tw-gradient-to)!important}

/* ---- logo loading: soft orange placeholder, clean fade-in ---- */
img.fox-img-pending{background:linear-gradient(90deg,rgba(255,106,0,.06),rgba(255,106,0,.14),rgba(255,106,0,.06));background-size:200% 100%;animation:foxImgShimmer 1.1s linear infinite;border-radius:6px}
img.fox-img-ready,img.fox-img-error{background:none;animation:none}
@keyframes foxImgShimmer{0%{background-position:200% 0}100%{background-position:-200% 0}}
'''

FOX_PERF_JS = r'''/* Fox FM helpers for satair_web: fast logo loading from cache + theme colour guard. */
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
'''


def task_theme(out):
    write(WEB + '/static/css/fox-theme.css', FOX_THEME_CSS)
    write(WEB + '/static/js/fox-perf.js', FOX_PERF_JS)
    idx = read(WEB + '/index.html')
    changed = []
    css_old = '<link href="./static/css/main.846da518.css" rel="stylesheet">'
    if 'fox-theme.css' not in idx:
        if css_old in idx:
            idx = idx.replace(css_old, css_old + '<link href="./static/css/fox-theme.css" rel="stylesheet">', 1)
            changed.append('css')
        else:
            out.append('WARN css anchor missing')
    js_old = '<script defer="defer" src="./static/js/main.8230c3b6.js"></script>'
    if 'fox-perf.js' not in idx:
        if js_old in idx:
            idx = idx.replace(js_old, '<script defer="defer" src="./static/js/fox-perf.js"></script>' + js_old, 1)
            changed.append('js')
        else:
            out.append('WARN js anchor missing')
    pc_old = '<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>'
    r2 = 'https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev'
    if r2 not in idx:
        if pc_old in idx:
            idx = idx.replace(pc_old, pc_old + '<link rel="preconnect" href="' + r2 + '" crossorigin><link rel="dns-prefetch" href="' + r2 + '">', 1)
            changed.append('preconnect')
        else:
            out.append('WARN preconnect anchor missing')
    write(WEB + '/index.html', idx)
    out.append('theme applied: ' + json.dumps(changed))


def task_player(out):
    src = read(PS)
    if 'stopCurrentNow' in src:
        out.append('player: already patched')
        return
    helper = ('    /** 1.6.16: cut the current source at once so switching between audio and radio starts instantly. */\n'
              '    private void stopCurrentNow() {\n'
              '        try {\n'
              '            if (player != null) {\n'
              '                player.stop();\n'
              '                player.clearMediaItems();\n'
              '            }\n'
              '        } catch (Throwable ignored) { }\n'
              '    }\n')
    anchor = '    public void setListener(Listener l) { listener = l; }\n'
    if anchor not in src:
        out.append('WARN setListener anchor missing')
        return
    src = src.replace(anchor, anchor + '\n' + helper, 1)
    reps = [
        ('player.setMediaSource(protectedSource(channel, grant));', 'stopCurrentNow();\n                player.setMediaSource(protectedSource(channel, grant), true);'),
        ('player.setMediaSource(protectedAnisSource(anisChannel, grant));', 'stopCurrentNow();\n                player.setMediaSource(protectedAnisSource(anisChannel, grant), true);'),
        ('player.setMediaSource(protectedSource(idx, grant));', 'stopCurrentNow();\n            player.setMediaSource(protectedSource(idx, grant), true);'),
        ('player.setMediaSource(protectedAnisSource(idx, grant));', 'stopCurrentNow();\n            player.setMediaSource(protectedAnisSource(idx, grant), true);'),
        ('player.setMediaItem(item(external.displayName(Lang.isEn(this)), urls[i]));', 'stopCurrentNow();\n                player.setMediaItem(item(external.displayName(Lang.isEn(this)), urls[i]));'),
        ('player.setMediaItem(item(nowName(), urls[urlTry]));', 'stopCurrentNow();\n                player.setMediaItem(item(nowName(), urls[urlTry]));'),
    ]
    counts = []
    for old, new in reps:
        c = src.count(old)
        counts.append(old[:46] + ' x' + str(c))
        src = src.replace(old, new)
    write(PS, src)
    out.append('player patched: ' + '; '.join(counts))
    out.append('stopCurrentNow calls: ' + str(src.count('stopCurrentNow()')))


def task_cleanup(out):
    files = [
        'src.tar.gz', 'sat-air-paths.txt',
        '.github/workflows/save-keystore-apk.yml',
        '.github/workflows/extract-paths.yml',
        '.github/workflows/import.yml',
        '.github/workflows/fox-patch.yml',
        'tools/fox_patch.py',
        WEB + '/404.html', WEB + '/IMPORT.html', WEB + '/LVS.html', WEB + '/SPORTS.html',
        WEB + '/auto-import.html', WEB + '/fetch-channels.html',
        WEB + '/cordova.js', WEB + '/cordova_plugins.js',
        WEB + '/logo.png', WEB + '/stadium-bg.jpg', WEB + '/asset-manifest.json',
        'tmp/fox-inspect.txt',
    ]
    nested = os.path.join(WEB, 'satair_web')
    if os.path.isdir(nested):
        for dp, dn, fn in os.walk(nested):
            for f in fn:
                files.append(os.path.join(dp, f))
    removed = []
    for f in sorted(set(files)):
        if os.path.exists(f):
            subprocess.check_call(['git', 'rm', '-r', '--quiet', '--ignore-unmatch', '--', f])
            removed.append(f)
    # prune now-empty dirs
    for d in ['tmp', 'tools', WEB + '/satair_web']:
        try:
            if os.path.isdir(d) and not os.listdir(d):
                os.rmdir(d)
        except Exception:
            pass
    out.append('cleanup removed %d paths:' % len(removed))
    for f in removed:
        out.append('  - ' + f)
    out.append('remaining tools dir: ' + str(os.path.isdir('tools')))


def main():
    task = sys.argv[1] if len(sys.argv) > 1 else 'theme'
    out = []
    if task == 'theme':
        task_theme(out)
    elif task == 'player':
        task_player(out)
    elif task == 'cleanup':
        task_cleanup(out)
    else:
        out.append('unknown task: ' + task)
    print('\n'.join(out))


if __name__ == '__main__':
    main()
