# Listening room on the Jelly Star

David wants the original glass shapes and beer colours, photographic foam and sloshing confined to the front pint.

Each glass starts empty. Once the tray reaches a detent, the front glass pours in about 1.7 seconds. A turn pauses an incomplete pour. Returning to a partly drunk glass restores its level. The other glasses sit level with no motion input. A phone already tipped far over during the pour must come closer to upright before the drink can spill.

The renderer uses the original profiles, volumes, haze and palette in `prototype/first-metre/pub-v05.js`. A locally packaged, AI-generated macro texture (`assets/ale-macro.webp`) supplies pores and backlit liquid. The head follows the moving surface. The beer stays clipped to the vessel and its exterior reflections and cold beads stay on the glass. The settled background is cached independently of the active glass. Missing or late-loading texture data falls back to the procedural colour and shading.

Run `node tools/check-pub.cjs` from the project root. It simulates gestures, gravity, timing and dispatch at 30 and 60 Hz with a stub canvas. For the visual check, open Listening and try:

- Start upright, then with the phone already tilted. Swivel through all five drinks, pausing on each. No stream should start halfway through a swipe.
- Tip and reverse the front glass. Watch the previously filled glasses behind it. They should stay still. Try returning to a partly finished pint.
- Empty a beer and verify the matching service opens once. Check the water's minute of listening, the manual shortcut and the return to the pipe.
- Check the frame rate on the Jelly Star with the real music service icons, especially when swiping a full tray.
