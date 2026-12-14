# Tartan material library

David's original gradient tartans: a shared material for every interface (classic pipe, First Metre, capture home, future layouts). This is not wallpaper; see the README design canon.

![Contact sheet](contact-sheet.webp)

## Rules

- `originals/` holds the files **exactly as supplied**: byte-identical, 2048 × 2048 WebP, checksummed in `manifest.json`. Never edit, recompress or overwrite them. Put any crop, recolour or downscale somewhere else (for example `derived/` or in a page's own `assets/`) and give it a new name.
- Artwork rights stay with David. A code licence chosen for this repository later doesn't cover these images unless he says so.
- New tartans get the next number (`tartan-12`, …). Existing IDs never change meaning.

## Contents

| ID | Source file | Notes |
|---|---|---|
| tartan-01 | 1000022948 | grey ground, magenta and cyan glitch panels, fine black rules |
| tartan-02 | 1000022949 | silver-grey ribbed bars fading into yellow-green, grain · **has transparency** |
| tartan-03 | 1000022950 | yellow-olive colourway of tartan-07 |
| tartan-04 | 1000022951 | paler near-twin of tartan-08 |
| tartan-05 | 1000022952 | peach and cream ground, violet grid lines |
| tartan-06 | 1000022953 | white bars over grey-violet glitch cells |
| tartan-07 | 1000022954 | green, lilac and teal glitch weave with black line drawing |
| tartan-08 | 1000022955 | magenta stripe into olive and lilac haze |
| tartan-09 | 1000022956 | black and lilac check with grain, yellow-green crosshair lines · **has transparency** |
| tartan-10 | 1000022957 | soft red, maroon and pale yellow blur · **tiles seamlessly** |
| tartan-11 | 1000022958 | magenta, red and violet stripes with fine bright cross-lines |

That's nine designs plus two variants (03 of 07, 04 of 08). `manifest.json` also records each file's size, SHA-256, a five-colour palette (most common first) and an edge-seam measurement.

## Tiling

Only **tartan-10** repeats without a visible join. The others show a seam when repeated edge to edge: their left/right and top/bottom edges differ by 11–46 grey levels, against 0.2–5.6 between neighbouring pixels inside each image. Use them as single panels, or mirror-repeat them, or make a seamless derivative.

## Using them

- **In a page under `prototype/`:** copy the size you need into that page's `assets/` as a derivative, for example a 1024 px WebP; the 2048 px originals are 45–930 KB each.
- **In the Android app:** `materials/` isn't packaged into the APK yet. When a page needs the originals themselves, add `materials/` as an asset source in `android/app/build.gradle.kts` so they're served at `https://appassets.androidplatform.net/assets/tartans/…`.
- **In code:** read `manifest.json` (`items[].file`, `palette`, `variantOf`, `edgeSeam.likelyTiles`).
