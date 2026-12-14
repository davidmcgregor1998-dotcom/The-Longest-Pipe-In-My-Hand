// Injected at document start on every bundled page (origin-restricted).
// Pages check this before using optional bridge actions, so the same page
// still works in a desktop browser, where none of these exist.
(function () {
  if (window.TLPCapabilities) return;
  Object.defineProperty(window, 'TLPCapabilities', {
    value: Object.freeze({
      version: 1,
      openEssential: true,                        // targets: camera, messages, calls
      capture: Object.freeze(['note', 'voice']),  // native append-only notes, voice recorder
      inspiration: true,                          // dispatch {type:'inspiration'} opens today's item
      broadcast: true                             // broadcast {minutes} starts a timed session
    }),
    writable: false,
    configurable: false
  });
})();
