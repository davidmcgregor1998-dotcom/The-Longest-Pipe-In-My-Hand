# Daily Driver 0.4 (issue #13): Android side

Builds on capture home v0.3 (#11). Everything here is reversible: Apps → HOME SCREEN INTERFACE still switches between Classic pipe, First Metre and Capture home v0.3.

## Proposed closed bridge contract (for the design track to confirm)

`window.TLPCapabilities` is injected at document start and frozen. A page checks it before showing a native action, and shows an explicit "not connected" state when it's missing (browser preview).

| Capability | Page sends | Native does |
|---|---|---|
| `capture: ['note','voice']`, `voiceCapture: true` | `capture {mode:"note"}` / `capture {mode:"voice"}` | Append-only notes / recorder (starts recording at once, big REC) |
| `music: ['player','recordings']` | `openMusic {target:"player"}` | Launches the music player David chose from installed apps. Asks once; clear "isn't available" if uninstalled |
| | `openMusic {target:"recordings"}` | Lists and plays saved TLP recordings. **Never starts recording**; NEW RECORDING is a separate explicit button |
| `assistantApp: true` | `assistant {}` | Launches the chosen assistant app (ChatGPT listed first if installed). Nothing is sent to it; no account access is claimed |
| `broadcast: true` | `broadcast {minutes: 1..180}` | Opens the native **broadcast terminal** preset to that duration. Nothing starts until START |
| `inspiration: true` | `inspiration {}` (empty payload only) | Opens today's item from the private archive folder in full |
| `openEssential: true` | `openEssential {target: camera\|messages\|calls}` | System camera / messaging / dialer |

Native → page (optional for the page to adopt): `TLPHost.setWalletPreview(url)` gives an `https://appassets.androidplatform.net/local/…` image for the wallet. Proposed page API: `TLP.setWalletPreview(url)`.

**Temporary adapter shims, to remove once the page adopts the contract:**
1. The Music room's "Open recordings" currently sends `capture {mode:"voice"}`, which would start recording. The adapter routes that one button to `openMusic {target:"recordings"}`.
2. The wallet tap goes native **only when an archive folder has been chosen**; otherwise the page's own `daily.js` wallet is untouched. While the native archive is in use, the adapter re-applies its preview after `TLPDaily.wallet()` redraws.

## What's real now

- **Music:** the chosen player, and saved recordings with playback.
- **Assistant:** handoff to the chosen installed app.
- **Broadcast terminal**:
  - Choose the app and 10/20/30 min, then explicit **START**.
  - During a session: **RETURN TO APP**, **FINISH NOW**.
  - One "time's up" notification (inexact alarm, within about 1 min) that taps home.
  - Notification permission is asked for only at the first START; sessions start either way.
  - Local session log: start, planned, actual, and how it ended (time up / finished early / replaced).
  - Labelled on screen: *"An intention, not a blocker. Nothing is blocked or hidden; every app stays reachable from Apps."* No accessibility, overlay, device-admin or usage-access permissions.
- **Private archive (#3/#10):**
  - A folder chosen with the Android picker (read access to that folder only).
  - Images, .txt/.md and .pdf, up to two folders deep.
  - Stable daily pick with SKIP; full content on tap; a preview in the wallet.
  - The choice and log live in app storage, so they **survive updates only once builds use the fixed signing key** (repo secret `TLP_DEBUG_KEYSTORE_B64`).
- **Apps chamber:**
  - Real installed icons, labels and filter.
  - Essentials.
  - Interface switch.
  - Inspiration, broadcast terminal, and the broadcast / music / assistant app choices.

## Automated test results (not hardware)

- **JVM unit tests:** bridge contract (including openMusic and inspiration), session log, daily pick, note log and page-note import, tilt maths.
- **Headless Chrome, home v0.3 at 349×621 with the real injected scripts:** exactly one message per tap for notes, voice, camera, messages, calls, Music "Open recordings" (→ recordings, not recorder), Assistant, Broadcast 30, and the wallet both without and with a native archive. The preview survives the page's redraw. No floating edge controls; no page errors.

## Jelly Star checklist (not yet run)

- [ ] Install over the previous build. Needs an uninstall unless the signing secret is set; copy `Android/media/com.longestpipe.tlp/` to the PC first.
- [ ] Note: typing, saving, the earlier-notes list; the "earlier notes added" toast once, if any page notes existed.
- [ ] Voice: permission prompt once, REC indicator visible, STOP saves, playback works.
- [ ] Camera, Messages, Phone from home open the system apps.
- [ ] Music room → Open recordings lists recordings and does **not** record.
- [ ] Apps → CHOOSE MUSIC PLAYER, then music player handoff (from the page, once it adds a player button).
- [ ] Assistant room → Open assistant: asks once (ChatGPT first), then opens it directly. Uninstall test: the "isn't available" dialog appears.
- [ ] Broadcast room → 20 minutes opens the terminal with 20 selected. START asks for notifications once, then opens the app. Back home → Apps → BROADCAST TERMINAL shows minutes left. FINISH NOW logs "finished early". A 10-minute session left to run produces one notification that taps home, logged "time up".
- [ ] Wallet: Apps → CHOOSE INSPIRATION FOLDER → pick a folder. The home wallet shows today's preview within a few seconds; tapping opens the full item; SKIP shows another.
- [ ] App icons in Apps are legible at the system font scale of 1.3.
- [ ] Classic and First Metre still selectable; Home, Back and the fallback screen behave as before.

## Listening chamber services (issue #22)

`openMusicService {service}` with `service` ∈ `spotify | bandcamp | nts | soundcloud` (any other key or value is
rejected). Native maps the id to a fixed package (`com.spotify.music`, `com.bandcamp.android`,
`com.ntslive.ntsradio`, `com.soundcloud.android`) and opens its launcher intent. If the app is missing, a dialog
asks: open the service's official website, get the app from Play, or cancel. It never opens a different service.
`TLPCapabilities.musicServices` lists the four ids. `<queries>` declares the four packages.
