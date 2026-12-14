// Android-owned adapter injected after a capture home page loads. It never edits the page
// and intercepts no clicks: since the 0.4 contract (#13/#15) the pages send every bridge
// message themselves. Native code only calls these pass-throughs to the page's window.TLP.
(function () {
  if (window.TLPHost) return;
  var call = function (name, args) {
    var t = window.TLP;
    if (!t || typeof t[name] !== 'function') return false;
    try { var r = t[name].apply(t, args || []); return r === undefined ? true : !!r; } catch (e) { return false; }
  };
  window.TLPHost = {
    version: 2,
    // Home button: close any chamber and return to the top of the pipe.
    home: function () { return call('home'); },
    // Back: close an open chamber; false when already on the pipe.
    back: function () { var t = window.TLP; return !!(t && typeof t.back === 'function' && t.back()); },
    // Today's archive preview (an https://appassets.androidplatform.net/local/… image) or null.
    setWalletPreview: function (url) { return call('setWalletPreview', [url]); },
    // Defensive lifecycle hook: silence Gyre Lite and the organ when the app pauses or the screen locks.
    stopInstruments: function () { return call('stopInstruments'); }
  };
})();
