// Android-owned adapter injected after a prototype page loads. It never edits the page.
// Pages that expose window.TLP (First Metre does) are driven only through it.
// Older pages without window.TLP are driven through their DOM hooks
// (#home, #back, #room, [data-room="Apps"]).
(function () {
  if (window.TLPHost) return;
  var q = function (s) { return document.querySelector(s); };
  var roomOpen = function () { var r = q('#room'); return !!r && !r.hidden; };

  window.TLPHost = {
    version: 1,
    // Return to the central junction and close any open chamber.
    home: function () {
      if (window.TLP && typeof window.TLP.home === 'function') return !!window.TLP.home();
      var h = q('#home'); if (h) { h.click(); return true; }
      // Design pass 1 removes the bottom bar: close any room and scroll to the junction directly.
      var room = q('#room'); if (room) room.hidden = true;
      var g = q('#ground');
      if (g) {
        var reduce = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
        g.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
        return true;
      }
      return false;
    },
    // Close an open chamber. Returns false when already on the pipe.
    // Native code supplies today's wallet preview (an image it rendered from the
    // private archive). Only the image is shared with the page, never file paths.
    setWalletPreview: function (url) {
      if (typeof url !== 'string' || url.indexOf('https://appassets.androidplatform.net/local/') !== 0) return false;
      var host = this;
      host._nativeArchive = true;
      host._walletUrl = url;
      var apply = function () {
        var w = document.querySelector('.tlp-wallet');
        if (!w) return false;
        var img = w.querySelector('img');
        if (!img) { img = document.createElement('img'); w.insertBefore(img, w.firstChild); }
        var txt = w.querySelector('.daily-wallet-text'); if (txt) txt.remove();
        img.src = host._walletUrl; img.alt = "Today's inspiration"; img.style.objectFit = 'cover';
        w.setAttribute('aria-label', "Open today's inspiration");
        return true;
      };
      // The page's web wallet (daily.js) redraws itself every minute; while the native
      // archive is in use, re-apply its preview after each redraw. Temporary until the
      // page adopts the native archive contract (#13).
      if (window.TLPDaily && typeof window.TLPDaily.wallet === 'function' && !window.TLPDaily.__tlpWrapped) {
        var orig = window.TLPDaily.wallet;
        window.TLPDaily.wallet = function () { var r = orig.apply(this, arguments); if (host._nativeArchive) apply(); return r; };
        window.TLPDaily.__tlpWrapped = true;
      }
      return apply();
    },
    back: function () {
      if (window.TLP && typeof window.TLP.back === 'function') return !!window.TLP.back();
      if (roomOpen()) { var b = q('#back'); if (b) { b.click(); return true; } }
      return false;
    }
  };

  // Wallet → native private archive, but only once David has chosen an archive
  // folder on the phone (native sets TLPHost._nativeArchive). Until then the page's
  // own web wallet (daily.js) works untouched.
  document.addEventListener('click', function (e) {
    var t = e.target && e.target.closest && e.target.closest('[data-action="wallet"]');
    var caps = window.TLPCapabilities;
    if (!t || !window.TLPNative || !caps || !caps.inspiration || !window.TLPHost._nativeArchive) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    window.TLPNative.dispatch(JSON.stringify({ version: 1, type: 'inspiration', payload: {} }));
  }, true);

  // Music room: the page's "Open recordings" currently sends capture {mode:"voice"},
  // which would start recording. Until the page sends openMusic {target:"recordings"}
  // (proposed in #13), route that one button to the recordings list instead.
  document.addEventListener('click', function (e) {
    var b = e.target && e.target.closest && e.target.closest('#roomBody button');
    var caps = window.TLPCapabilities;
    if (!b || !window.TLPNative || !caps || !caps.music) return;
    if ((b.textContent || '').trim().toLowerCase() !== 'open recordings') return;
    e.preventDefault();
    e.stopImmediatePropagation();
    window.TLPNative.dispatch(JSON.stringify({ version: 1, type: 'openMusic', payload: { target: 'recordings' } }));
  }, true);

  // With a native bridge present, the Apps chamber is the native list.
  // Pages with window.TLP already send openApp themselves, so leave them alone.
  document.addEventListener('click', function (e) {
    if (window.TLP) return;
    var t = e.target && e.target.closest && e.target.closest('[data-room="Apps"]');
    if (!t || !window.TLPNative) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    window.TLPNative.dispatch(JSON.stringify({ version: 1, type: 'openApp', payload: {} }));
  }, true);
})();
