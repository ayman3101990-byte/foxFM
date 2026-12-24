/* Fox FM: full English translation layer for satair_web (lists, labels, teams, leagues, channels).
   Active only when app language = English. Arabic is restored when language goes back. */
(function () {
  'use strict';
  if (window.__foxI18n) return;
  window.__foxI18n = true;

  var MAP_URL = 'https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/names_map.json';

  var UI = {
    'الرئيسية':'Home','مباريات':'Matches','القنوات':'Channels','إذاعات':'Radio','ملفات':'Files','المفضلة':'Favorites',
    'الإعدادات':'Settings','بحث':'Search','الكل':'All','اليوم':'Today','أمس':'Yesterday','غداً':'Tomorrow','غدا':'Tomorrow',
    'مباشر':'Live','انتهت':'Finished','لم تبدأ':'Not started','مباشر الآن':'Live now','قادمة':'Upcoming','السابقة':'Previous',
    'ترتيب':'Standings','جدول':'Table','ملخص':'Summary','تفاصيل':'Details','المزيد':'More','رجوع':'Back','إغلاق':'Close',
    'حفظ':'Save','إلغاء':'Cancel','تأكيد':'Confirm','موافق':'OK','نعم':'Yes','لا':'No','تحديث':'Refresh','إعادة المحاولة':'Retry',
    'خطأ':'Error','لا توجد بيانات':'No data','لا توجد نتائج':'No results','جاري التحميل':'Loading','متصل':'Online','غير متصل':'Offline',
    'كرة القدم':'Football','رياضة':'Sports','أخبار':'News','قرآن':'Quran','أناشيد':'Nasheed','ثقافة':'Culture','أطفال':'Kids',
    'الدوري':'League','الدوريات':'Leagues','الفريق':'Team','الفرق':'Teams','البطولة':'Competition','القناة':'Channel','المحطة':'Station',
    'الدولة':'Country','الموقع':'Location','الملعب':'Stadium','المعلق':'Commentator','الوقت':'Time','التاريخ':'Date',
    'الجولة':'Round','المجموعة':'Group','نقاط':'Points','لعب':'Played','فاز':'Won','تعادل':'Draw','خسر':'Lost','له':'GF','عليه':'GA','الفارق':'GD',
    'القائمة':'List','إضافة للمفضلة':'Add to favorites','إزالة من المفضلة':'Remove from favorites',
    'تشغيل':'Play','إيقاف':'Stop','صوت':'Volume','جودة':'Quality','متوسط':'Medium','عالي':'High','منخفض':'Low',
    'تعذر التشغيل':'Playback failed','أعد المحاولة':'Try again','نسخ الرابط':'Copy link','مشاركة':'Share','تنزيل':'Download'
  };

  var dict = {};
  var orig = new WeakMap();
  var origAttr = new WeakMap();
  var ATTRS = ['placeholder', 'title', 'aria-label', 'alt'];

  function isEn() { try { return localStorage.getItem('lang') === 'en'; } catch (e) { return false; } }
  function keyOf(s) { return String(s == null ? '' : s).replace(/\s+/g, ' ').trim(); }
  function hasAr(s) { return /[\u0600-\u06FF]/.test(s); }

  function lookup(txt) {
    var k = keyOf(txt);
    if (!k) return null;
    var v = dict[k] || UI[k];
    if (!v) return null;
    var lead = (txt.match(/^\s*/) || [''])[0];
    var trail = (txt.match(/\s*$/) || [''])[0];
    return lead + v + trail;
  }

  function translateText(node) {
    var cur = node.nodeValue || '';
    if (!orig.has(node)) {
      if (!hasAr(cur)) return;
      var t = lookup(cur);
      if (t === null) return;
      orig.set(node, cur);
      node.nodeValue = t;
    } else if (orig.get(node) !== cur) {
      orig.delete(node);
      if (hasAr(cur)) { var t2 = lookup(cur); if (t2 !== null) { orig.set(node, cur); node.nodeValue = t2; } }
    }
  }

  function restoreText(node) {
    if (!orig.has(node)) return;
    node.nodeValue = orig.get(node);
    orig.delete(node);
  }

  function translateAttr(el, name) {
    var cur = el.getAttribute(name);
    if (!cur) return;
    var store = origAttr.get(el) || {};
    if (store[name] === undefined) {
      if (!hasAr(cur)) return;
      var t = lookup(cur);
      if (t === null) return;
      store[name] = cur; origAttr.set(el, store);
      el.setAttribute(name, t);
    } else if (store[name] !== cur) {
      delete store[name];
    }
  }

  function walk(node) {
    if (!node) return;
    if (node.nodeType === 3) { translateText(node); return; }
    if (node.nodeType !== 1) return;
    var tag = node.tagName;
    if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'TEXTAREA' || tag === 'NOSCRIPT') return;
    for (var a = 0; a < ATTRS.length; a++) translateAttr(node, ATTRS[a]);
    for (var c = node.firstChild; c; c = c.nextSibling) walk(c);
  }

  function walkRestore(node) {
    if (!node) return;
    if (node.nodeType === 3) { restoreText(node); return; }
    if (node.nodeType !== 1) return;
    var store = origAttr.get(node);
    if (store) {
      for (var name in store) if (Object.prototype.hasOwnProperty.call(store, name)) node.setAttribute(name, store[name]);
      origAttr.delete(node);
    }
    for (var c = node.firstChild; c; c = c.nextSibling) walkRestore(c);
  }

  var timer = null;
  function pass() {
    if (timer) return;
    timer = setTimeout(function () {
      timer = null;
      try { if (isEn()) walk(document.body); else walkRestore(document.body); } catch (e) { }
    }, 100);
  }

  var baseSet = window.__foxSetEnDict;
  window.__foxSetEnDict = function (list) {
    try { if (baseSet) baseSet(list); } catch (e) { }
    for (var i = 0; i < (list || []).length; i++) {
      var r = list[i];
      if (r.h && r.he) dict[keyOf(r.h)] = r.he;
      if (r.a && r.ae) dict[keyOf(r.a)] = r.ae;
      if (r.l && r.le) dict[keyOf(r.l)] = r.le;
    }
    pass();
  };

  function loadNames() {
    try {
      fetch(MAP_URL, { mode: 'cors', credentials: 'omit' })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (d) {
          if (!d || typeof d !== 'object') return;
          for (var k in d) if (Object.prototype.hasOwnProperty.call(d, k) && typeof d[k] === 'string') dict[keyOf(k)] = d[k];
          pass();
        })
        .catch(function () { });
    } catch (e) { }
  }

  window.addEventListener('storage', function (ev) { if (!ev || ev.key === 'lang') pass(); });
  try {
    var _set = localStorage.setItem.bind(localStorage);
    localStorage.setItem = function (k, v) { try { _set(k, v); } catch (e) { } if (k === 'lang') pass(); };
  } catch (e2) { }

  function start() {
    loadNames();
    pass();
    try {
      var mo = new MutationObserver(function () { pass(); });
      mo.observe(document.body, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ATTRS });
    } catch (e3) { }
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
