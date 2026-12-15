# The wet window — v0.5

The instrument remains a fixed foreground object in its existing scroll container. A separate WebGL camera looks through a stationary, seeded water-height texture. Each ray is rotated in three axes (yaw and pitch from the current two-angle native feed, plus a small artistic roll coupled to lateral tilt), then sampled from either a genuine spherical panorama or an overscanned rectilinear photo. Water-height gradients refract the rays and add subtle highlights and shadows. A light stationary fog layer is independent. This is rotation-only perspective, not depth reconstruction, 6DoF tracking or a camera feed.

The new local image files window-pano.jpg and window-pano-preview.jpg are byte-identical to Matthew Petroff's Pannellum example panorama and preview:
- https://github.com/mpetroff/pannellum/blob/master/examples/examplepano.jpg
- https://github.com/mpetroff/pannellum/blob/master/examples/examplepano-preview.jpg
- Copyright Matthew Petroff; [CC BY-SA 3.0 Unported](https://creativecommons.org/licenses/by-sa/3.0/), per https://github.com/mpetroff/pannellum/blob/master/readme.md. The bundled photos are unmodified. Screen presentation applies a wet-glass optical treatment. Retain attribution and the license link in redistributed builds.

Each unlock advances to the next of three bundled Isle of Wight photographs by Shlumble. Each photo has its own resting crop. The cottage and road appear to the left of the instrument. A missing photo falls back to its own heading in the panorama.
- window-0.webp: Mottistone Common panorama, Shlumble, [CC0](https://creativecommons.org/publicdomain/zero/1.0/), https://commons.wikimedia.org/wiki/File:Mottistone_Common_panorama.jpg
- window-1.webp: Field at Newtown, IW (3), Shlumble, CC0, https://commons.wikimedia.org/wiki/File:Field_at_Newtown,_IW_(3).jpg
- window-2.webp: Looking down Skinners Hill, Shlumble, CC0, https://commons.wikimedia.org/wiki/File:Looking_down_Skinners_Hill.jpg

All three WebPs are checked in. To rebuild them, run `python3 prototype/first-metre/import-window-photos.py` from the repository root with Pillow and internet access. The launcher reads only bundled relative URLs.

## Android integration

The Android development branch has a separate scene-v05.js renderer with time-of-day lighting and animated water. This photographic prototype is independent. When integrating, mount only one renderer, preserve the native tilt and unlock handlers, Love room, wallet and notifications, and keep the existing motion feed to Gyre. In the photographic version, call TLPWindow.orient(beta,gamma) with shaped angles, and TLPWindow.unlock() once per actual unlock. The optional per-photo centre is in normalised image coordinates and fades towards the optical centre in wider layouts.

## Native packaging and QA

- Package window-v05.js, window-v05.css, assets/window-pano.jpg, assets/window-pano-preview.jpg, and all three assets/window-{0,1,2}.webp files. Include this attribution in app notices or use the Archive's Landscape credit disclosure.
- Existing TLP.orientation(beta,gamma) consumes native screen-relative shaped angles, centred at 45/0. Gyre's raw three-axis motion and acceleration remain untouched. Browser preview re-centres its first real sensor sample and also supports mouse movement. For RAW native tilt mode, the old 45-degree baseline remains an assumption; calibrate using device feedback rather than changing Gyre.
- No extra native sensor permission, no network, no scroll-driven rotation, no background loops. Only a true unlock calls nextScene; ordinary visibility/resume does not advance it. Selected index is stored locally. Respect reduced motion. WebGL frame size <=900px on long axis, image texture <=3072px, fixed wet map generated on resize. Animation stops when pose converges or document is hidden.
- CSS perspective fallback uses the local photographic preview and fixed 2D rain if WebGL is missing or lost; it does not show distinct panorama headings. Keep v04/rollback.
- Run `node prototype/first-metre/window-v05.test.cjs` for 13,200 projection samples, local asset checks, CSS fallback, motion, unlock races and resume behaviour. Actual WebGL and Jelly Star sensor sign, sensitivity, frame pacing, background opacity, and perceived optics need verification. This is not an assertion of full 3D parallax. Do not change the approved pipe foreground or audio engine to address background.
