// Android-owned adapter injected after prototype/index.html loads.
// It does not modify the prototype; it only reads its public DOM hooks
// (#home, #back, #room, [data-room="Apps"]) so the native shell can drive
// Home/Back and route the Apps chamber to the native app list.
// Proposed follow-up for the design track: expose window.TLP.home()/back()
// directly so this file can shrink to nothing.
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
    }
  };

  // With a native bridge present, the Apps chamber is the native list.
  document.addEventListener('click', function (e) {
    var t = e.target && e.target.closest && e.target.closest('[data-room="Apps"]');
    if (!t || !window.TLPNative) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    window.TLPNative.dispatch(JSON.stringify({ version: 1, type: 'openApp', payload: {} }));
  }, true);
})();
