/* Fox FM i18n: merge R2 ui_map.json into the dictionary */
(function () {
  'use strict';
  var UI_MAP_URL = 'https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/ui_map.json';
  function keyOf(s) { return String(s == null ? '' : s).replace(/\s+/g, ' ').trim(); }
  window.__foxUiMap = {};
  window.__foxLookupUi = function (txt) {
    var k = keyOf(txt);
    return (k && Object.prototype.hasOwnProperty.call(window.__foxUiMap, k)) ? window.__foxUiMap[k] : null;
  };
  try {
    fetch(UI_MAP_URL, { mode: 'cors', credentials: 'omit' })
      .then(function (r) { return r.ok ? r.json() : null; })
      .then(function (d) {
        if (!d || typeof d !== 'object') return;
        window.__foxUiMap = d;
        try { window.dispatchEvent(new Event('fox-uimap')); } catch (e) { }
      })
      .catch(function () { });
  } catch (e) { }
})();
