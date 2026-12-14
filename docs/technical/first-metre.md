# First Metre on Android (issue #8)

Owner: Claude for the Android side. `prototype/first-metre/` comes from the design track (branch `chatgpt/first-metre-v02`) and is merged **unchanged**.

## How to try it, and how to undo it

1. Install `the-longest-pipe.apk` from the `latest-test-build` release.
2. Open **Apps** (on the pipe or in First Metre). Under **HOME SCREEN INTERFACE**, tap **FIRST METRE (EXPERIMENT)**. The home screen reloads as First Metre.
3. To go back, open Apps again and tap **CLASSIC PIPE**. If First Metre fails to load, the fallback screen has **BACK TO CLASSIC PIPE**.

Classic is the default and stays the default. The setting is stored only on the phone. Notes saved in each interface are kept separately in that interface's own local storage.

## What native code does

| Page asks for | Android does |
|---|---|
| `TLP.orientation(beta, gamma)` | Game rotation vector (gyro + accelerometer, no compass) → rotation matrix remapped to the current screen rotation → W3C beta/gamma, using the same decomposition Chrome uses. Sent at most 30 times a second, and only when it changes by ≥0.3°. |
| `TLP.unlock()` | Fired by `ACTION_USER_PRESENT`, which Android sends only when you unlock the phone. If you unlock into another app, the scene change waits until you next see the home screen. Simply coming back from an app does **not** count. |
| `TLP.home()` / `TLP.back()` | Called from the Home button and the Back gesture through the existing adapter. |
| `openApp {}` | Opens the native Apps list (sent by the page itself; the adapter doesn't add a second message). |
| `capture {mode:"voice"}`, `assistant`, `openArchive`, `broadcast {minutes}` | Validated, then shown as a short "mock" message. Capture accepts only no mode or `"voice"`; anything else is rejected. |

**One input path.** The page also listens for the browser's own `deviceorientation`. On First Metre, `tlp/native-tilt.js` runs at document start through `addDocumentStartJavaScript`, before any page script, and stops those events. A headless Chrome test showed that a blocker added after page load doesn't stop them.

**When sensors run:** only while the home screen is in front, the page has loaded, First Metre is selected and "Remove animations" is off. They stop in `onPause`, so also when the screen locks. No background service and no wake-up sensors.

**Reduced motion:** with Settings → Accessibility → "Remove animations" on, no tilt is sent and browser tilt stays blocked, so the landscape is still.

## Verified so far

- CI: debug build, unit tests (`OrientationMathTest`, bridge tests including capture modes), lint.
- Headless Chrome at the Jelly Star viewport (349×621 CSS px), with a fake native bridge:
  - `window.TLP` exposes `home, back, orientation, unlock`.
  - `unlock()` advances the scene (view0 → view1).
  - Native tilt moves the landscape, and browser tilt is blocked.
  - An Apps tap sends exactly one `openApp {}`.
  - Back closes an open room and returns false on the pipe; Home scrolls to the top.
  - No page errors.

## Not verified (needs the Jelly Star)

- [ ] Tilt direction and strength feel right. The page centres on beta 45° (a typical reading angle), which may need calibrating for how David actually holds it.
- [ ] Scene changes once per real unlock (PIN, pattern or fingerprint), and not when returning from an app or turning the screen on without unlocking.
- [ ] Frame pacing while tilting, and memory with the four background images.
- [ ] Battery over ~30 minutes on the home screen with First Metre selected.
- [ ] Apps list, Home, Back and the fallback screen with First Metre selected.
- [ ] A note saved in First Metre survives a reboot.
- [ ] The switch back to Classic works from Apps and from the fallback screen.

## Limitations

- With no screen lock at all, Android sends the unlock signal every time the screen turns on.
- The landscapes are procedural stand-ins and the pipe cutouts are approximate (see the experiment's own README).
- First Metre has a scene button top right and a ⌂ button bottom right. That conflicts with David's earlier "no buttons at the bottom or right edge" direction (#6); that's for the design track to resolve.
- The 30 Hz tilt updates go through `evaluateJavascript`. If frame pacing suffers on the G99, the next step is a cheaper channel (`WebMessagePort`).
