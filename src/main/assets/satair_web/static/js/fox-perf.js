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
