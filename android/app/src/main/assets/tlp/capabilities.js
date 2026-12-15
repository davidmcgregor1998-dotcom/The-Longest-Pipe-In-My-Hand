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
      voiceCapture: true,                         // a real recorder exists (not a stub)
      inspiration: true,                          // dispatch {type:'inspiration'} opens today's item
      broadcast: true,                            // broadcast {minutes} opens the session terminal (explicit start)
      music: Object.freeze(['player', 'recordings']), // openMusic {target}
      musicServices: Object.freeze(['spotify', 'bandcamp', 'nts', 'soundcloud']), // openMusicService {service}; missing app → asks
      assistantApp: true,
      notices: true,                              // openNotices {}; TLPNotices.set(groups, allowed) is called natively
      love: Object.freeze(['breathe', 'move', 'glow', 'prayers', 'prayer']), // openLove {target}: native practices + prayer folder                         // assistant {} hands off to the chosen installed app
      gyreRawMotion: /*GYRE*/false                // TLP.gyreMotion + TLP.gyreAccel are fed (set natively)
    }),
    writable: false,
    configurable: false
  });
})();
