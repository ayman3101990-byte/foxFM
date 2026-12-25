/* Fox FM i18n: translate satair_web UI text with ui_map.json from R2 (english only). */
(function () {
  'use strict';
  if (window.__foxUiI18n) return;
  window.__foxUiI18n = true;
  var URL_ = 'https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/ui_map.json';
  var map = {};
  var orig = new WeakMap();
  var origAttr = new WeakMap();
  var ATTRS = ['placeholder', 'title', 'aria-label', 'alt'];
  var HIDE_TEXTS = ['\u0625\u062e\u0641\u0627\u0621 \u0627\u0644\u0628\u0637\u0648\u0644\u0629', 'Hide competition', '\u0631\u062c\u0648\u0639', 'Back'];
  function isEn() { try { return localStorage.getItem('lang') === 'en'; } catch (e) { return false; } }
  function keyOf(s) { return String(s == null ? '' : s).replace(/\s+/g, ' ').trim(); }
  function hasAr(s) { return /[\u0600-\u06FF]/.test(s); }
  function lookup(txt) {
    var k = keyOf(txt);
    if (!k || !hasAr(txt)) return null;
    var v = map[k];
    if (!v) return null;
    var lead = (txt.match(/^\s*/) || [''])[0];
    var trail = (txt.match(/\s*$/) || [''])[0];
    return lead + v + trail;
  }
  function tText(n) {
    var cur = n.nodeValue || '';
    if (!orig.has(n)) {
      var t = lookup(cur);
      if (t === null) return;
      orig.set(n, cur); n.nodeValue = t;
    } else if (orig.get(n) !== cur) {
      orig.delete(n);
      var t2 = lookup(cur);
      if (t2 !== null) { orig.set(n, cur); n.nodeValue = t2; }
    }
  }
  function rText(n) { if (orig.has(n)) { n.nodeValue = orig.get(n); orig.delete(n); } }
  function tAttr(el, name) {
    var cur = el.getAttribute(name);
    if (!cur) return;
    var st = origAttr.get(el) || {};
    if (st[name] === undefined) {
      var t = lookup(cur);
      if (t === null) return;
      st[name] = cur; origAttr.set(el, st); el.setAttribute(name, t);
    } else if (st[name] !== cur) delete st[name];
  }
  function walk(n) {
    if (!n) return;
    if (n.nodeType === 3) { tText(n); return; }
    if (n.nodeType !== 1) return;
    var tag = n.tagName;
    if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'TEXTAREA' || tag === 'NOSCRIPT') return;
    for (var a = 0; a < ATTRS.length; a++) tAttr(n, ATTRS[a]);
    for (var c = n.firstChild; c; c = c.nextSibling) walk(c);
  }
  function walkR(n) {
    if (!n) return;
    if (n.nodeType === 3) { rText(n); return; }
    if (n.nodeType !== 1) return;
    var st = origAttr.get(n);
    if (st) { for (var k in st) if (Object.prototype.hasOwnProperty.call(st, k)) n.setAttribute(k, st[k]); origAttr.delete(n); }
    for (var c = n.firstChild; c; c = c.nextSibling) walkR(c);
  }
  function hideBlocked() {
    try {
      var els = document.querySelectorAll('button, [role="menuitem"], li');
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (el.getAttribute('data-fox-hide') === '1') continue;
        var t = keyOf(el.textContent || '');
        if (!t || t.length > 40) continue;
        for (var j = 0; j < HIDE_TEXTS.length; j++) {
          if (t === HIDE_TEXTS[j]) { el.style.display = 'none'; el.setAttribute('data-fox-hide', '1'); break; }
        }
      }
    } catch (e) { }
  }
  var timer = null;
  function pass() {
    if (timer) return;
    timer = setTimeout(function () {
      timer = null;
      try {
        if (isEn()) walk(document.body); else walkR(document.body);
        hideBlocked();
      } catch (e) { }
    }, 80);
  }
  function load() {
    try {
      fetch(URL_, { mode: 'cors', credentials: 'omit' })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (d) {
          if (!d || typeof d !== 'object') return;
          map = d;
          pass();
        })
        .catch(function () { });
    } catch (e) { }
  }
  function start() {
    load();
    pass();
    try {
      var mo = new MutationObserver(function () { pass(); });
      mo.observe(document.body, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ATTRS });
    } catch (e2) { }
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
