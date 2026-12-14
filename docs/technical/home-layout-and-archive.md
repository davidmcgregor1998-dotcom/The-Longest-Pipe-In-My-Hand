# Home layouts, daily inspiration and morning configuration (issue #10, spec only)

Status: **specification**. Nothing in this document is implemented except where marked. It sets the rules native code will enforce before any of it ships.

## 1. Local layout import and reset

The design track's `home-layout.js` defines a version 1 layout (`{version:1, parts:[…]}`) and exposes `TLP.setHomeLayout(layout)`. Native code **does not call it yet**. Before it does, native code must re-validate every layout itself; the page's validator is a convenience, not a security boundary.

### Package format (proposed, v1)

A layout arrives as a single `.tlplayout` file, which is a ZIP containing:

```
layout.json      required: {"version":1,"parts":[…]}
images/*.webp    optional: images referenced as "images/<name>.webp"
```

Rules, all enforced natively:

| Rule | Limit |
|---|---|
| File size | ≤ 8 MB in total; ≤ 1.5 MB per image; ≤ 40 parts |
| Allowed entries | `layout.json` and `images/*.{webp,png,jpg}`. Anything else (HTML, JS, SVG, fonts, nested ZIPs, paths containing `..` or starting with `/`) rejects the **whole** package |
| Images | Decoded with Android's image decoder and re-encoded to WebP before use, so no original bytes reach the WebView. Maximum 2048 px on the longest side |
| Kinds | Only the page's closed set: `body, clock, rainbow, notes, voice, camera, messages, calls, wallet, image` |
| Required parts | `body, clock, notes, voice, camera, messages, calls, wallet`: a layout can't remove essentials |
| Geometry | Every part inside 0–100 % on both axes |
| Touch targets | Each action part ≥ 44 × 44 dp **at the real viewport** (349 × 621 dp on the Jelly Star), computed natively, not trusted from the file |
| Occlusion | Each action part keeps ≥ 70 % of its area unobstructed by any part drawn above it. `image` parts draw beneath action parts unless that rule still holds |
| Strings | `id` matches `[a-z0-9_-]{1,40}`. There are no free-text, URL or HTML fields; images are referenced only by `images/<name>` |

Passing to the page: native code builds a fresh JSON object containing only the validated fields. Images are given as `https://appassets.androidplatform.net/layouts/<hash>.webp` URLs served by the asset loader from app-private storage, never as data URLs or file paths.

### Import flow

1. Apps → Home screen interface → Import layout… opens the Android file picker (the Storage Access Framework, so no storage permission is needed).
2. Validation runs. The result is one screen: a preview, plus every rejection reason in plain words.
3. **Try for this session** applies the layout until the next reboot or reset. **Keep** stores it.
4. Only the last three kept layouts are retained.

### Reset (always available)

- Apps → Home screen interface → **Reset home layout** returns to the built-in default.
- On the fallback screen: the same reset button.
- If a stored layout fails validation at load (for example after an app update), the built-in default is used and a one-line notice appears.
- `adb shell pm clear com.longestpipe.tlp` resets everything, including notes in app storage. That's a last resort; Android/media captures survive it.

## 2. Daily inspiration from a private archive

### Source

- A folder **David chooses on the phone** through the file picker. The app gets persistent read access to that folder only.
- Supported items: images (`webp/png/jpg`), poems or texts (`.txt`, `.md`), and reading-list documents (`.md`, `.pdf`).
- Nothing from the archive is ever committed to Git, uploaded or sent to a model unless David asks.
- The PC side (getting the folder onto the phone) is #3's sync design. Until then, copying a folder over USB works.

### Choosing today's item (stable for the day)

```
index = SHA-256(local install salt + "YYYY-MM-DD") mod N, over the archive's file list sorted by path
```

- The same item all day, a different one tomorrow, with no network needed.
- The install salt is random per install, so the sequence is personal.
- Adding or removing files only changes the choice from the next day: the list is snapshotted at first unlock.
- **Skip** shows the next item for the rest of the day. It's never compulsory.

### Display

- The home wallet shows a preview: an image crop, the first lines of a poem, or a document title.
- Tapping opens the **complete** item natively: a full image viewer, a text reader with no truncation, or the system PDF viewer through a content URI, read-only.
- The page receives only `{kind, title, previewUrl}` through a new bridge action `TLP.setInspiration(...)`, to be proposed. File paths never cross into the page.

## 3. Morning configuration (model only, nothing enforced)

The model has to be able to express this, without anything being built as a gate now:

```json
{
  "version": 1,
  "morning": {
    "trigger": "firstUnlockAfter",      // first unlock after a local time, e.g. "05:00"
    "after": "05:00",
    "steps": [
      {"kind": "morningPages", "optional": true},
      {"kind": "somatic", "gesture": "still", "optional": true},
      {"kind": "inspiration", "optional": true}
    ],
    "skip": "always",                    // a visible skip on every step; never removable
    "essentials": "always"               // Phone, Messages, Camera and emergency stay reachable on every step
  }
}
```

Constraints that the validator will hard-code:
- Every step is `optional: true`. A non-optional step is rejected.
- `skip` and `essentials` can't be set to anything else.
- Nothing runs on the lock screen. The system's secure lock and emergency dialer are never replaced or delayed.
- The somatic step uses the probe's stillness detector (#2), foreground only, with a touch fallback.
- Morning Pages saves to the same append-only note log, as dated entries tagged `[morning]`.

## 4. Implemented now (issue #10, Android side)

| Item | State |
|---|---|
| Append-only notes (`capture {mode:"note"}`) | Implemented; unit-tested |
| Voice recorder (`capture {mode:"voice"}`) | Implemented; not yet tested on device |
| `openEssential` camera / messages / calls + `window.TLPCapabilities` | Implemented; parser unit-tested; headless check of page → bridge messages |
| Wider tilt range (re-centring + 2.5× gain) | Implemented; unit-tested; feel not yet verified on device |
| Layout import / reset, daily inspiration, morning model | This spec only |
