// Injected at document start (before any page script) on experimental pages only.
// Native code sends screen-relative tilt through TLP.orientation(), so the
// browser's own deviceorientation events are stopped before page listeners,
// which are always registered later, can see them. One input path, never two.
(function () {
  if (window.__tlpNativeTilt) return;
  window.__tlpNativeTilt = true;
  window.addEventListener('deviceorientation', function (e) { e.stopImmediatePropagation(); }, true);
})();
