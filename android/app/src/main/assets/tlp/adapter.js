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
      var imgs = document.querySelectorAll('.tlp-wallet img');
      for (var i = 0; i < imgs.length; i++) { imgs[i].src = url; imgs[i].alt = "Today's inspiration"; imgs[i].style.objectFit = 'cover'; }
      return imgs.length > 0;
    },
    back: function () {
      if (window.TLP && typeof window.TLP.back === 'function') return !!window.TLP.back();
      if (roomOpen()) { var b = q('#back'); if (b) { b.click(); return true; } }
      return false;
    }
  };

  // Capture-first home (home-v03): its Note control opens the page's single-slot
  // local note. With the native bridge, notes go to the append-only native log
  // instead, so an earlier note can never be overwritten.
  // Request to the design track: dispatch capture {mode:"note"} from the page
  // when TLPCapabilities.capture includes "note", and this block can go.
  document.addEventListener('click', function (e) {
    var t = e.target && e.target.closest && e.target.closest('[data-action="notes"]');
    var caps = window.TLPCapabilities;
    if (!t || !window.TLPNative || !caps || !caps.capture || caps.capture.indexOf('note') < 0) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    window.TLPNative.dispatch(JSON.stringify({ version: 1, type: 'capture', payload: { mode: 'note' } }));
  }, true);

  // Capture home's wallet opens today's item natively (full image, poem or PDF).
  document.addEventListener('click', function (e) {
    var t = e.target && e.target.closest && e.target.closest('[data-action="wallet"]');
    var caps = window.TLPCapabilities;
    if (!t || !window.TLPNative || !caps || !caps.inspiration) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    window.TLPNative.dispatch(JSON.stringify({ version: 1, type: 'inspiration', payload: {} }));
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
