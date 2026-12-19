# Pub meeting minutes — 19 Dec 2026 (David + friend, testing the iBeer Listening room)

Verdict: "elite". Logged so a later session can pick the ideas up.

## Done the same night (in the build)
- Bubbles pop with a small ring at the top instead of vanishing.
- Tilt smoothed and less sloshy; surface ripples instead of moving as one stiff line.
- Pour rate grows with how far past the lip it's tipped (trickle → gush); stream arcs, thins,
  breaks into drops.
- Spotify = cloudy German wheat beer (Erdinger-style) in a tall weizen glass with a huge head.
- Different glasses: Bandcamp hipster IPA in a stemmed teku, NTS stout in a tulip pint,
  SoundCloud hazy IPA in a nonic.
- A glass of water on the tray (found funny). Drinking it starts a minute of listening prompts
  written in the fog, after Pauline Oliveros's Deep Listening.

## Ideas, not built
- **Many more drinks**, once there are more services than four: a flagon, mead in a (see-through)
  Viking horn, champagne flute, espresso martini, half-pint, IPA flagon. Pick favourites rather
  than only beer. Needs more streaming services/apps to map to (Tidal, YouTube Music, radio…).
- **Bubble Solution idea-generation app** (as a band tool).
- **Potion-making app**: mixing ingredients/drinks as play.
- **Powder Game for music**: the old browser sandbox (falling powders, elements reacting) as a
  music-making alchemy toy — materials make sounds as they fall, burn, mix. Possibly the potion
  game and this are one thing.

## Open questions
- How many glasses fit on the tray before it stops working on the Jelly Star's screen.
- Which drink goes with which app (Bandcamp was argued between mead, IPA flagon and hipster IPA).

## For design (ChatGPT): where the pub lives
Everything is in `prototype/first-metre/pub-v05.js` (one canvas, no images except the app icons
the phone sends). Safe to change without touching physics:
- `DRINK` — per app: colours `[top, deep, head]`, `haze` (cloudiness), `glass`, `head` and `vol`
  (shares of the glass), `water:true` for clear drinks.
- `GLASSES` — glass profiles: right-hand half-widths from rim (y 0) to bottom, in glass heights;
  `glass(profile,{stem:[y0,y1,width],foot})` for stemmed glasses. The physics reads the same
  profile, so any closed shape pours correctly; keep the rim as the first point.
- `drawGlass()` — highlights, base, rim, condensation; `printLogo()` — how the icon is printed;
  `drawPour()` — the stream. The water glass's prompts are `LISTEN`.
Test page: `first-metre/home-v05.html` → Listening; `TLPPub._gravity(x,y)` tips it from the console.
