# Somatic input (issue #2)

Owner: Claude. Covers `android/probe/` (a separate test app) and this document. Nothing here is part of the launcher, and nothing here blocks the first milestone.

## Status

| Item | State |
|---|---|
| Probe app `TLP Probe` (`com.longestpipe.tlp.probe`) | Built in CI; on the Releases page as `tlp-probe.apk` |
| Twist / stillness detector | Unit-tested on the JVM (`SomaticDetectorTest`) |
| Anything on the Jelly Star | **Not tested yet.** The capability matrix below is filled from David's probe report |

## Capability matrix

"Documented" means it's on Unihertz's own spec sheet. "Tested" comes only from a probe report from the actual phone.

| Capability | Documented | Tested on Jelly Star | Notes |
|---|---|---|---|
| Accelerometer ("G-sensor") | Yes | **Present**: `sh3001_acc` (Senodia), up to 200 Hz | Twist and stillness both need it |
| Gyroscope | Yes | **Present**: `sh3001_gyro` (Senodia), up to 200 Hz | Twist needs it. Gesture behaviour pending |
| Compass / magnetometer | Yes | **Present**: `st480ms` | Not used yet |
| Proximity | Yes | **Present**, binary near/far (max range 1), wake-up sensor | Possible "phone face-down / in pocket" signal |
| Ambient light | Yes | **Present**: `ucs146e1_als` | Possible "dark room" signal |
| Extra MTK virtual sensors | — | **Present**: gravity, linear acceleration, game/geo rotation vector, step counter/detector, significant motion, tilt, wake gesture, device orientation | Wake gesture and tilt are hardware-backed wake-up sensors; worth a look later |
| Programmable key | Yes | pending | First report captured no key events; not yet clear whether keys were pressed |
| Rear LEDs | Yes (pulse with sounds / notifications) | **Partial.** A notification lit the LED, but it ignored the requested light-blue colour. David has never seen it any other colour | Treat the colour as fixed by hardware or ROM; apps may only switch it on. Probe 0.2 tests sound-driven pulsing |
| Front camera (face / pose) | 8 MP | not probed | See the comparison below; no camera in the probe |
| OS version | Android 13 at launch | **Android 13, API 33**, build `Jelly_Star_EEA_20230627` (launch firmware) | The Android 16 mention on one Unihertz page doesn't apply to this phone |

Display, from the probe: 480×854 px at **220 dpi**, so about **349×621 dp**, which is larger than the 240 dp first assumed. System font scale is **1.3**. WebView is Chrome 158.

First report, 14 Dec 2026: calibration ran while the phone was hand-held, giving a 2.49 m/s² threshold, about ten times too loose. Probe 0.2 ignores the starting tap, rejects a phone that's moving, and caps the threshold at 0.6 m/s².

## How to run the probe

1. Install `tlp-probe.apk` from the Releases page. It's a separate app, so it doesn't replace or touch the launcher.
2. Open **TLP Probe**. The device, display, WebView and sensor list fill in on their own.
3. Tap **CALIBRATE STILLNESS** and hold the phone still on a table for 2 seconds.
4. Tap **TURN GESTURES ON**:
   - Twist your wrist quickly about a quarter turn, both ways, five times each.
   - Hold the phone still in your hand for a few seconds, three times.
   - Note any twist or still events that fired when you didn't mean them to.
5. Press the programmable key: a short press, a long press, and a double press if the system offers one. Press the volume keys too.
6. Tap **TEST NOTIFICATION LIGHT**. Allow notifications, lock the screen and watch the back of the phone.
7. Tap **COPY REPORT** and paste it into the chat, along with what the LEDs did and any wrong or missed gestures.

From probe 0.2 the app walks through these steps itself: one step per screen, live counters, and LED answers recorded in the report.

## Detector design (`SomaticDetector.kt`)

- **Twist:** the gyroscope's rotation rate about the phone's long axis (device Y) is integrated over a sliding 450 ms window. A turn of 75° or more within the window fires one event with a direction. A 900 ms refractory period stops one movement from firing twice. Slow turns, like reading the phone while walking, stay under the threshold.
- **Stillness:** the spread of accelerometer magnitude across a 1.5 s window is compared against a threshold. Calibration measures 2 s of the device's own noise and sets the threshold to 3× that spread (minimum 0.08 m/s²). It fires once per still period and re-arms only after clear movement.
- **Constraints:**
  - It is opt-in, foreground-only, and listeners are unregistered in `onPause`.
  - No background service, no wake-up sensors, nothing recorded or sent.
  - Detected events give a short haptic tick.
  - Keys are logged but never consumed, so volume, power and the system shortcut keep working.

Thresholds are starting guesses and get tuned from the probe report.

## Proposed input event contract (native → page)

Somatic events go from native code to the page as DOM events, so `prototype/` can listen or ignore them without a new bridge method:

```js
window.addEventListener('tlp:somatic', e => {
  // e.detail = {"version":1,"type":"twist","direction":1}   // +1 / -1
  // e.detail = {"version":1,"type":"still"}
  // e.detail = {"version":1,"type":"key","name":"programmable","press":"short|long"}   // only if the key reaches apps
});
```

Rules:
- Every somatic action is a shortcut for something that also has a touch control. No function depends on movement.
- Off by default, with a single native setting to enable it. The page never turns sensors on.
- Never gates access: no "hold still to unlock", no mandatory movement.
- Never runs when the launcher isn't in front.

## Face / pose: options compared (paper only, nothing built)

| | ML Kit Pose Detection | MediaPipe Pose Landmarker |
|---|---|---|
| What it gives | 33 body landmarks (face points, hands, feet) with per-point confidence | 33 3D landmarks, optional segmentation mask |
| Variants | Base (faster) and Accurate SDKs | Lite / Full / Heavy model bundles |
| Live mode | `STREAM_MODE` tracks the most prominent person between frames | `LIVE_STREAM` runs async and drops frames when busy |
| Status | Beta | Stable task API |
| Published Helio G99 numbers | None found | None found |

For the Jelly Star, neither has published numbers on this chip, so this has to be measured: frames per second and battery drain over five minutes. If it's ever built:
- Front camera only, at low resolution (about 320×240).
- The Lite or Base model, throttled to about 10 detections per second.
- Explicit per-session opt-in, and the camera releases as soon as the view leaves the screen.
- No frames stored or transmitted.
- Android's own camera-in-use indicator stays visible; no workaround for it.

**Recommendation:** don't start camera work until the accelerometer, gyroscope and key are proven and actually wanted. Head nods or face presence need the camera, so they cost battery and privacy. Twist and stillness need neither.

## Limitations

- Twist assumes the phone is held roughly upright. A phone lying flat and spun on a table also rotates, but about a different axis, so it won't count.
- Walking produces accelerometer noise: stillness won't fire while walking, which is intended.
- Android throttles sensor rates for apps in the background. This design never runs there anyway.
- Whether the programmable key reaches apps is ROM-specific. If it doesn't, the only route is the system's own key-mapping setting (for example, set it to open the launcher). An accessibility service is out of scope.
