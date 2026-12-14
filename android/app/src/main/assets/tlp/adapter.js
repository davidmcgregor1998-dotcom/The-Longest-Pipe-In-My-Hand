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
    back: function () {
      if (window.TLP && typeof window.TLP.back === 'function') return !!window.TLP.back();
      if (roomOpen()) { var b = q('#back'); if (b) { b.click(); return true; } }
      return false;
    },
    // Called by native code for experimental pages: native, screen-relative tilt
    // arrives through TLP.orientation(), so the browser's own deviceorientation
    // events are stopped before the page sees them. One input path, never two.
    useNativeOrientation: function () {
      if (this._nativeOrientation) return true;
      this._nativeOrientation = true;
      window.addEventListener('deviceorientation', function (e) { e.stopImmediatePropagation(); }, true);
      return true;
    }
  };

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
