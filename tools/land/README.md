# Window landscapes

`gen.py OUTDIR` renders the four depth-layered window views used by `prototype/first-metre/scene-v05.js`
(dawn, day, dusk, night × sky/far/mid/near, plus a flat composite). Same place in every light; moderate
lens defocus because the eye is focused on the glass. Requires numpy and opencv-python.

To use a real photograph instead, supply `<phase>-sky.webp` (opaque) and `<phase>-far/mid/near.webp`
(transparent) at 540×960 in `prototype/first-metre/assets/land/`; the shader only needs those files.
