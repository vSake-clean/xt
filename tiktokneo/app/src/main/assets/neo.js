/*
 * TikTok Neo - skrypt wstrzykiwany do strony tiktok.com na starcie dokumentu.
 *  1. Filtr reklam: usuwa reklamy z danych feedu (JSON), ZANIM strona je wyświetli,
 *     więc w feedzie ich nie ma i nie da się na nie przewinąć.
 *  2. Wpis "Ustawienia TikTok Neo" w menu ☰ strony (otwiera natywne ustawienia).
 *  3. Ukrywanie zachęt "Otwórz aplikację" (opcjonalnie).
 * Konfigurację (obiekt JSON) wstawia aplikacja w znacznik na końcu pliku.
 */
(function (CFG) {
  'use strict';
  if (window.__neoLoaded) return;
  window.__neoLoaded = true;
  window.__neo = { removed: 0 };

  function send(msg) {
    try {
      if (window.NeoBridge && window.NeoBridge.postMessage) window.NeoBridge.postMessage(String(msg));
    } catch (e) { /* brak mostka: ignoruj */ }
  }

  /* ---------------- 1. Filtr reklam (dane) ---------------- */

  var AD_MARKER = /"(?:isAd|is_ad|is_ads|isAds|isSponsored)"\s*:\s*true|"(?:ad_info|adInfo|awemeRawAd|raw_ad_data)"\s*:\s*\{\s*"/;
  var removed = 0, reported = 0, reportTimer = 0;

  function nonEmpty(o) {
    if (!o || typeof o !== 'object') return false;
    for (var k in o) { if (Object.prototype.hasOwnProperty.call(o, k)) return true; }
    return false;
  }

  // Czy element listy feedu jest reklamą? Sprawdza też typowe opakowania (item, itemStruct...).
  function isAdItem(it, nested) {
    if (!it || typeof it !== 'object' || Array.isArray(it)) return false;
    if (it.isAd === true || it.is_ad === true || it.is_ads === true || it.isAds === true || it.isSponsored === true) return true;
    if (nonEmpty(it.ad_info) || nonEmpty(it.adInfo) || nonEmpty(it.awemeRawAd) || nonEmpty(it.raw_ad_data)) return true;
    if (!nested) {
      return isAdItem(it.item, true) || isAdItem(it.itemStruct, true) ||
             isAdItem(it.aweme_info, true) || isAdItem(it.aweme, true);
    }
    return false;
  }

  function clean(node, depth, budget) {
    if (!node || typeof node !== 'object' || depth > 12 || budget.n-- <= 0) return;
    if (Array.isArray(node)) {
      for (var i = node.length - 1; i >= 0; i--) {
        if (isAdItem(node[i], false)) { node.splice(i, 1); removed++; }
        else clean(node[i], depth + 1, budget);
      }
    } else {
      for (var k in node) {
        if (Object.prototype.hasOwnProperty.call(node, k)) {
          var v = node[k];
          if (v && typeof v === 'object') clean(v, depth + 1, budget);
        }
      }
    }
  }

  function report() {
    window.__neo.removed = removed;
    if (reportTimer) return;
    reportTimer = setTimeout(function () {
      reportTimer = 0;
      var d = removed - reported;
      if (d > 0) { reported = removed; send('ads:' + d); }
    }, 1500);
  }

  function cleanIfAds(text, obj) {
    if (!CFG.ads || typeof text !== 'string' || text.length < 200 || !AD_MARKER.test(text)) return;
    var before = removed;
    try { clean(obj, 0, { n: 300000 }); } catch (e) { /* nie psuj strony */ }
    if (removed !== before) report();
  }

  // a) JSON.parse - łapie fetch().then(r => r.text()), XHR responseText i dane SSR strony.
  var origParse = JSON.parse;
  var neoParse = function parse(text, reviver) {
    var res = origParse.apply(JSON, arguments);
    if (res && typeof res === 'object') cleanIfAds(text, res);
    return res;
  };
  try { neoParse.toString = function () { return origParse.toString(); }; } catch (e) { /* ignore */ }
  JSON.parse = neoParse;

  // b) Response.json() - natywnie nie przechodzi przez JSON.parse, więc kierujemy przez text().
  if (window.Response && Response.prototype && Response.prototype.json) {
    var origJson = Response.prototype.json;
    Response.prototype.json = function () {
      if (!CFG.ads) return origJson.apply(this, arguments);
      return this.text().then(function (t) { return JSON.parse(t); });
    };
  }

  // c) XMLHttpRequest z responseType = 'json'.
  var XHR = window.XMLHttpRequest && XMLHttpRequest.prototype;
  var respDesc = XHR && Object.getOwnPropertyDescriptor(XHR, 'response');
  if (respDesc && respDesc.get && window.WeakSet) {
    var seen = new WeakSet();
    Object.defineProperty(XHR, 'response', {
      configurable: true,
      enumerable: respDesc.enumerable,
      get: function () {
        var r = respDesc.get.call(this);
        if (CFG.ads && r && typeof r === 'object' && !seen.has(r)) {
          seen.add(r);
          try { cleanIfAds(JSON.stringify(r), r); } catch (e) { /* ignore */ }
        }
        return r;
      }
    });
  }

  // Tylko w głównej ramce: zmiany w wyglądzie strony.
  if (window.top !== window) return;

  /* ---------------- 2. Wpis ustawień w menu ☰ ---------------- */

  var GEAR = '<svg viewBox="0 0 24 24" fill="currentColor" xmlns="http://www.w3.org/2000/svg">' +
    '<path d="M19.43 12.98c.04-.32.07-.64.07-.98s-.03-.66-.07-.98l2.11-1.65a.5.5 0 0 0 .12-.64l-2-3.46a.5.5 0 0 0-.61-.22l-2.49 1a7.3 7.3 0 0 0-1.69-.98l-.38-2.65A.49.49 0 0 0 14 2h-4a.49.49 0 0 0-.49.42l-.38 2.65c-.61.25-1.17.58-1.69.98l-2.49-1a.5.5 0 0 0-.61.22l-2 3.46a.49.49 0 0 0 .12.64l2.11 1.65c-.04.32-.07.65-.07.98s.03.66.07.98l-2.11 1.65a.5.5 0 0 0-.12.64l2 3.46c.12.22.39.3.61.22l2.49-1c.52.4 1.08.73 1.69.98l.38 2.65c.03.24.24.42.49.42h4c.25 0 .46-.18.49-.42l.38-2.65c.61-.25 1.17-.58 1.69-.98l2.49 1c.23.09.49 0 .61-.22l2-3.46a.5.5 0 0 0-.12-.64l-2.11-1.65zM12 15.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7z"/></svg>';

  // Element listy menu: link albo jego opakowanie, jeśli opakowanie zawiera tylko ten link.
  function unitOf(el) {
    while (el.parentElement && el.parentElement !== document.body &&
           el.parentElement.children.length === 1) el = el.parentElement;
    return el;
  }

  function injectMenu() {
    if (document.querySelector('[data-neo="settings"]')) return;
    var links = document.querySelectorAll('a[data-e2e^="nav-"]');
    if (!links.length) return;
    // Wstawiamy pod główną grupą menu (Dla Ciebie / Obserwowani / Sklep): ostatni link
    // z tej samej grupy co pierwszy. Inne linki "nav-" (np. Trendy pod stopką) pomijamy.
    var group = unitOf(links[0]).parentElement;
    var unit = unitOf(links[0]);
    for (var i = 1; i < links.length; i++) {
      var u = unitOf(links[i]);
      if (u.parentElement === group) unit = u;
    }
    var clone = unit.cloneNode(true);
    clone.setAttribute('data-neo', 'settings');
    var all = [clone].concat(Array.prototype.slice.call(clone.querySelectorAll('*')));
    all.forEach(function (el) {
      if (el.removeAttribute) {
        el.removeAttribute('href');
        el.removeAttribute('id');
        if (el.getAttribute('data-e2e')) el.setAttribute('data-e2e', 'neo-settings');
        el.removeAttribute('aria-current');
      }
    });
    // Tekst: pierwszy niepusty węzeł tekstowy = nasza etykieta, reszta pusta.
    var walker = document.createTreeWalker(clone, NodeFilter.SHOW_TEXT, null);
    var n, first = true;
    while ((n = walker.nextNode())) {
      if (n.nodeValue.trim()) { n.nodeValue = first ? CFG.menuLabel : ''; first = false; }
    }
    if (first) {
      var span = document.createElement('span');
      span.textContent = CFG.menuLabel;
      clone.appendChild(span);
    }
    // Ikona: zębatka w rozmiarze ikony oryginalnego wpisu.
    var svg = clone.querySelector('svg');
    var orig = unit.querySelector('svg');
    var box = orig ? orig.getBoundingClientRect() : null;
    if (svg) {
      var tmp = document.createElement('div');
      tmp.innerHTML = GEAR;
      var gear = tmp.firstChild;
      ['width', 'height', 'class', 'style'].forEach(function (a) {
        var v = svg.getAttribute(a);
        if (v) gear.setAttribute(a, v);
      });
      if (!gear.getAttribute('width')) { gear.setAttribute('width', '1em'); gear.setAttribute('height', '1em'); }
      if (box && box.width > 4) {
        gear.style.width = box.width + 'px';
        gear.style.height = box.height + 'px';
      }
      svg.parentNode.replaceChild(gear, svg);
    }
    // Etykieta w jednej linii, jak pozostałe wpisy.
    all.forEach(function (el) { if (el.style) el.style.whiteSpace = 'nowrap'; });
    clone.style.cursor = 'pointer';
    clone.setAttribute('role', 'button');
    clone.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      send('settings');
    }, true);
    unit.parentNode.insertBefore(clone, unit.nextSibling);
  }

  /* ---------------- 3. Zachęty "Otwórz aplikację" ---------------- */

  var OPEN_APP = /^(Otwórz aplikację|Otwórz TikToka|Pobierz aplikację|Pobierz TikToka|Open app|Open TikTok|Get app|Get the app|Get TikTok App|Open in app)$/i;
  var NOT_NOW = /^(Nie teraz|Not now)$/i;

  function textOf(el) { return (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim(); }

  function hidePrompts() {
    if (!CFG.noAppPrompts) return;
    var els = document.querySelectorAll('button, a, [role="button"]');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el.getAttribute('data-neo')) continue;
      var t = textOf(el);
      if (!t || t.length > 30) continue;
      if (OPEN_APP.test(t)) {
        el.style.setProperty('display', 'none', 'important');
      } else if (NOT_NOW.test(t) && el.offsetParent !== null) {
        // Kliknij "Nie teraz" tylko w okienku, które namawia do aplikacji.
        var box = el, hit = false;
        for (var up = 0; up < 6 && box; up++) {
          box = box.parentElement;
          if (box && /aplikacj|TikToka|\bapp\b/i.test(textOf(box))) { hit = true; break; }
        }
        if (hit && !el.__neoClicked) { el.__neoClicked = true; el.click(); }
      }
    }
  }

  /* ---------------- 4. Zapas: reklama z etykietą w samym widoku ---------------- */

  var AD_LABEL = /^(Sponsorowane|Sponsored|Reklama|Promowane|Promoted|Treść sponsorowana)$/;

  function hideLabeledAds() {
    if (!CFG.ads) return;
    var vh = window.innerHeight || 800;
    var cands = document.querySelectorAll('span, div, p');
    for (var i = 0; i < cands.length; i++) {
      var el = cands[i];
      if (el.children.length || el.__neoAdChecked) continue;
      var t = (el.textContent || '').trim();
      if (t.length > 25 || !AD_LABEL.test(t)) continue;
      el.__neoAdChecked = true;
      // Szukaj pełnoekranowego elementu feedu z filmem.
      var box = el;
      while (box && box !== document.body) {
        if (box.offsetHeight >= vh * 0.7 && box.querySelector('video')) {
          box.style.setProperty('display', 'none', 'important');
          removed++;
          report();
          break;
        }
        box = box.parentElement;
      }
    }
  }

  /* ---------------- Pętla obserwacji DOM ---------------- */

  var pending = false;
  function tick() {
    pending = false;
    try { injectMenu(); } catch (e) { /* ignore */ }
    try { hidePrompts(); } catch (e) { /* ignore */ }
    try { hideLabeledAds(); } catch (e) { /* ignore */ }
  }
  function schedule() {
    if (pending) return;
    pending = true;
    setTimeout(tick, 250);
  }
  function start() {
    tick();
    new MutationObserver(schedule).observe(document.documentElement, { childList: true, subtree: true });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})(__NEO_CFG__);
