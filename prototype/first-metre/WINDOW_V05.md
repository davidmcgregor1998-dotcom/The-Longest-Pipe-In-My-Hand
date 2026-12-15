# The wet window — v0.5

The instrument remains a fixed foreground object in its existing scroll container. A separate WebGL camera looks through a stationary, seeded water-height texture. Each ray is rotated in three axes (yaw and pitch from the current two-angle native feed, plus a small artistic roll coupled to lateral tilt), then sampled from either a genuine spherical panorama or an overscanned rectilinear photo. Water-height gradients refract the rays and add subtle highlights and shadows. A light stationary fog layer is independent. This is rotation-only perspective, not depth reconstruction, 6DoF tracking or a camera feed.

The new local image files window-pano.jpg and window-pano-preview.jpg are byte-identical to Matthew Petroff's Pannellum example panorama and preview:
- https://github.com/mpetroff/pannellum/blob/master/examples/examplepano.jpg
- https://github.com/mpetroff/pannellum/blob/master/examples/examplepano-preview.jpg
- Copyright Matthew Petroff; [CC BY-SA 3.0 Unported](https://creativecommons.org/licenses/by-sa/3.0/), per https://github.com/mpetroff/pannellum/blob/master/readme.md. The bundled photos are unmodified. Screen presentation applies a wet-glass optical treatment. Retain attribution and the license link in redistributed builds.

The initial three unlock views are headings within this one actual 360-degree photograph; they are not three different photographs. A selected Isle of Wight set can replace the headings independently:
- window-0.webp: Mottistone Common panorama, Shlumble, [CC0](https://creativecommons.org/publicdomain/zero/1.0/), https://commons.wikimedia.org/wiki/File:Mottistone_Common_panorama.jpg
- window-1.webp: Field at Newtown, IW (3), Shlumble, CC0, https://commons.wikimedia.org/wiki/File:Field_at_Newtown,_IW_(3).jpg
- window-2.webp: Looking down Skinners Hill, Shlumble, CC0, https://commons.wikimedia.org/wiki/File:Looking_down_Skinners_Hill.jpg

Run `python3 prototype/first-metre/import-window-photos.py` from the repository root with Pillow installed and Internet access; commit the resulting local assets after reviewing their crops. The selected photos were inspected and licenses verified, but direct downloads to the design container failed. Until imported, the existing fully committed panorama supplies all three views. No network requests are made by the launcher: only bundled relative URLs.

## Native packaging and QA

- Package window-v05.js, window-v05.css, assets/window-pano.jpg, assets/window-pano-preview.jpg, and the optional window-0/1/2.webp. Include this attribution in app notices or use the Archive's Landscape credit disclosure.
- Existing TLP.orientation(beta,gamma) consumes native screen-relative shaped angles, centred at 45/0. Gyre's raw three-axis motion and acceleration remain untouched. Browser preview re-centres its first real sensor sample and also supports mouse movement. For RAW native tilt mode, the old 45-degree baseline remains an assumption; calibrate using device feedback rather than changing Gyre.
- No extra native sensor permission, no network, no scroll-driven rotation, no background loops. Only a true unlock calls nextScene; ordinary visibility/resume does not advance it. Selected index is stored locally. Respect reduced motion. WebGL frame size <=900px on long axis, image texture <=3072px, fixed wet map generated on resize. Animation stops when pose converges or document is hidden.
- CSS perspective fallback uses the local photographic preview and fixed 2D rain if WebGL is missing or lost; it does not show distinct panorama headings. Keep v04/rollback.
- Numerical projection sweep passed 1,445 assertions including extreme angles, aspect and source-aspect coverage. Actual WebGL and Jelly Star sensor sign, sensitivity, frame pacing, background opacity, and perceived optics need verification. This is not an assertion of full 3D parallax. Do not change the approved pipe foreground or audio engine to address background.
