# Gyre raw motion feed (issue #20)

Native feeds Gyre with the same values the original MobMuPlat Android app sends to Pd,
so the factory-tones worklet sees what the original patch saw.

| Page call | Source | Conversion | Rate |
|---|---|---|---|
| `TLP.gyreMotion(roll, pitch, yaw)` | `TYPE_ROTATION_VECTOR` (fallback `TYPE_GAME_ROTATION_VECTOR` only if absent) | `values[0..2] × π`, original order and sign | `SENSOR_DELAY_NORMAL` |
| `TLP.gyreAccel(g)` | `TYPE_ACCELEROMETER` | `√(x²+y²+z²) / 10` (MobMuPlat divides by 10, not 9.80665) | `SENSOR_DELAY_NORMAL` |

Reference: MobMuPlat-Android `MainActivity.onSensorChanged` (public source). Natural orientation
on the Jelly Star is portrait, so MobMuPlat's tablet axis swap does not apply.

- `TLPCapabilities.gyreRawMotion` is `true` only when both sensors exist.
- No smoothing, centring, clamping, gain or tilt mode; reduce-motion does not disable it
  (it is sound input, not animation). The landscape tilt (`TLP.orientation`) is unchanged and separate.
- Runs only while the home is in front and the page is ready; stops in `onPause` (Home, app switch,
  screen lock) alongside `stopInstruments()`. Nothing recorded, no network.
- `gyre-tones-worklet.js` is packaged from `prototype/first-metre/` and loads over the
  `appassets` HTTPS origin.

Not yet done: original-Pd vs worklet A/B with a recorded sensor stream, and on-device listening.
The browser preview divides by 9.80665, a 2% difference from the native value; harmless, but
noted for parity tests.
