# Launcher foundation (issue #1)

Owner: Claude. Covers `android/` and this document. `prototype/` is packaged as-is and never edited from this track.

## Status

| Area | State |
|---|---|
| Debug APK | Builds in CI (`.github/workflows/android.yml`), downloadable as the `tlp-debug-apk` artifact |
| Bridge parser | Unit-tested on the JVM (`BridgeProtocolTest`) |
| Behaviour on Jelly Star | **Untested.** See the hardware checklist below |
| Behaviour on any emulator | Untested |

Nothing here should be described as Jelly Star compatible until the checklist has been run on the device.

## Device assumptions

From Unihertz's published spec sheet: Android 13 (API 33), 3.0" LCD at 480 × 854, Helio G99, 8 GB RAM.

Not yet verified on hardware:
- Display density. At 320 dpi the WebView viewport is about 240 × 427 CSS px. The prototype caps its width at 360 px, so it should fill the screen, but its 55 px footer and 40 px rail take a larger share at that size.
- The installed Android System WebView version. `100dvh` needs Chromium 108 or later.
- Whether Unihertz's ROM keeps the standard "Default home app" picker (`Settings.ACTION_HOME_SETTINGS`). There is a fallback to the default-apps screen.

Build settings: `minSdk 26`, `targetSdk 34`, `compileSdk 35`. Target 34 only changes behaviour on Android 14 and later, so on the Jelly Star the app behaves as on API 33.

## Why a WebView adapter instead of Compose

- The visual language is changing quickly in `prototype/`. Packaging that file directly means every design iteration reaches the phone with no translation step and no fork between two UIs.
- The bridge contract is already defined around `window.TLPNative.dispatch`. A native dispatcher can replace it later without renaming any action.
- The native side stays small: one WebView host, one app list, one fallback.

Cost: a WebView home screen starts more slowly than a native one after a cold kill, and depends on the system WebView staying healthy. The fallback screen covers the second risk. If cold-start time on the Jelly Star is bad, revisit with Compose and keep the same action IDs.

## Structure

```
android/app/src/main/
  AndroidManifest.xml          HOME/DEFAULT + LAUNCHER filters, <queries> for launchable apps, no permissions
  assets/tlp/adapter.js        Android-owned shim injected after the page loads
  java/com/longestpipe/tlp/
    MainActivity.kt            WebView host, Home/Back, bridge origin check, fallback
    AppsActivity.kt            Native Apps chamber (essentials + installed apps, filter)
    Ui.kt                      Black / off-white / monospace / 1px outline helpers
    apps/AppCatalog.kt         LauncherApps listing and launching (main + work profile)
    apps/Essentials.kt         Phone, messages, camera, settings, choose home app
    bridge/BridgeProtocol.kt   v0 envelope parser, closed action set
    bridge/NativeBridge.kt     @JavascriptInterface → parser
    bridge/ActionRouter.kt     Action → native behaviour (live or mock)
```

`prototype/` is added as an extra asset source directory in `app/build.gradle.kts` and served from `https://appassets.androidplatform.net/assets/index.html` through `WebViewAssetLoader`. That keeps `localStorage` working without enabling file access.

## Home and Back

| Input | Result |
|---|---|
| Home button, set as default home | Returns to `02 / CENTRAL JUNCTION` and closes any chamber |
| Home button from another app or the Apps list | Same. `singleTask` clears the Apps list above the main activity |
| Back with a chamber open | Closes the chamber (`#back`) |
| Back on the pipe, set as default home | Nothing, like other launchers |
| Back on the pipe, opened as a normal app | Moves the task to the background |
| Back in the Apps list | Returns to the pipe |

`adapter.js` drives these through the prototype's DOM hooks: `#home`, `#back`, `#room[hidden]` and `[data-room="Apps"]`. If the design track renames them, Home and Back stop working in the shell.

**Request to the design track:** expose `window.TLP.home()` and `window.TLP.back()` (back returns `true` if it closed something). The adapter already prefers these when they exist, and the DOM coupling can then be removed.

## Bridge v0 as implemented

The envelope is exactly the one in the README. Rejection rules:

- the message is longer than 4096 characters, or is not a JSON object
- `version` is not the integer 1
- `type` is missing or unknown
- `payload` is present but not an object

| type | payload | Behaviour now |
|---|---|---|
| `openApp` | `{}` | **Live.** Opens the native Apps chamber |
| `openApp` | `{"package":"com.example"}` | **Live.** Launches the app only if LauncherApps resolves it. Package names must match the Java identifier pattern |
| `broadcast` | `{"minutes":1..180}` | Mock: a toast says nothing is blocked |
| `capture` / `openArchive` / `assistant` | ignored | Mock: a toast |

Two interpretations to review:
- Empty `openApp` means "show the list". The contract has no separate list action, and this avoids adding a sixth type.
- With the bridge present, the prototype's `dispatch()` returns `true`, so its own demo text for Broadcast doesn't appear. The native toast replaces it.

Security notes:
- The bridge accepts calls only while the WebView is on the bundled origin.
- Navigation to any other origin is refused.
- File and content access are off.
- Geolocation and multiple windows are disabled.
- No action can carry a URL, intent, shell command or path.
- No permissions are requested.
- WebView remote debugging is enabled in debug builds only.

## Escape routes

The phone must never get stuck in this app.

1. **Apps → CHOOSE HOME APP** opens the system default-home picker.
2. If the WebView is missing, fails to load or crashes, a native fallback screen shows Apps, Reload and every essential, including CHOOSE HOME APP. The next Home press retries the instrument.
3. Settings → Apps → Default apps → Home app.
4. `adb uninstall com.longestpipe.tlp`
5. Android safe mode disables third-party apps, including this one, and returns to the stock launcher.

## Build

From CI: open the latest **android** workflow run on the branch and download `tlp-debug-apk`.

Locally, with JDK 17 and the Android SDK (or Android Studio):

```
cd android
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The wrapper pins Gradle 8.11.1 but has no `distributionSha256Sum` yet, because the environment it was generated in couldn't reach services.gradle.org. Add it on the next local build.

## Hardware checklist (Jelly Star, not yet run)

- [ ] Install the debug APK. It opens from the app drawer as a normal app.
- [ ] The pipe renders full height; the clock and date update; the rail and footer are fully visible; nothing scrolls sideways.
- [ ] Rail jumps 01–05 work. Chambers open, and Capture or Writing text survives a reboot (localStorage).
- [ ] Settings → Default apps → Home app lists "The Longest Pipe". Select it.
- [ ] Home from inside another app returns to the central junction.
- [ ] Home with a chamber open closes it and goes to the junction.
- [ ] Back with a chamber open closes it. Back on the pipe does nothing.
- [ ] APPS (footer or junction) opens the native list. The count matches the installed apps, the filter works, and tapping launches an app.
- [ ] Long-press on an app opens its App info.
- [ ] Each essential opens: PHONE (dialer), MESSAGES, CAMERA, SETTINGS, CHOOSE HOME APP.
- [ ] The Broadcast chamber's 10/20/30 buttons show the mock toast. Nothing is blocked.
- [ ] Incoming calls, notifications, the lock screen and the emergency dialer are unaffected.
- [ ] Note the cold start after `adb shell am force-stop com.longestpipe.tlp` followed by Home (seconds until the pipe is visible).
- [ ] Note the WebView version (Settings → Apps → Android System WebView).
- [ ] Fallback: with the pipe visible, force-stop Android System WebView in App info. The fallback screen should appear, and Home or RELOAD should bring the pipe back.
- [ ] Switch back to the stock launcher via CHOOSE HOME APP.

## Out of scope for this milestone

Camera, overlays, accessibility services, root, background services, usage access, notification listeners, app blocking, file sync, assistant calls. Issues #2–#4 cover those.
