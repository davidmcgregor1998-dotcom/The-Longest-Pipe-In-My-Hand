"""Depth-layered window view for TLP: one place (moorland edge seen across fields), four lights.

Each scene -> sky / far / mid / near layers (RGBA WebP, 540x960, includes overscan) + a flat
composite for the no-WebGL fallback. Moderate lens defocus: the eye focuses on the glass.
"""
import sys, os
import numpy as np, cv2

W, H = 540, 960
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
G = np.random.default_rng(1998)          # geometry seed: same place in every light


def fbm2(seed, octaves=5, base=4, aspect=1.0):
    r = np.random.default_rng(seed)
    acc = np.zeros((H, W), np.float32); amp = 1.0; tot = 0
    for o in range(octaves):
        gh, gw = max(2, int(base * 2 ** o * aspect)), max(2, int(base * 2 ** o))
        g = r.random((gh, gw)).astype(np.float32)
        acc += amp * cv2.resize(g, (W, H), interpolation=cv2.INTER_CUBIC); tot += amp; amp *= 0.5
    return acc / tot


def ridge1d(seed, base, amp, octaves=6, f0=2.0):
    r = np.random.default_rng(seed)
    x = np.linspace(0, 1, W)
    y = np.full(W, base, np.float32); a = amp
    for o in range(octaves):
        n = int(f0 * 2 ** o) + 2
        pts = r.random(n)
        y += a * (np.interp(x, np.linspace(0, 1, n), pts) - 0.5) * 2
        a *= 0.5
    return cv2.GaussianBlur(y.reshape(1, -1), (0, 0), 3).ravel()


yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)

# ---- shared geometry -------------------------------------------------------------
far_ridge = ridge1d(11, H * 0.44, H * 0.045, f0=1.5)
far_ridge2 = ridge1d(12, H * 0.475, H * 0.03, f0=2.5)
mid_top = ridge1d(21, H * 0.56, H * 0.03, f0=1.2)
near_top = ridge1d(31, H * 0.86, H * 0.022, f0=7)
field_noise = fbm2(41, 5, 3)
cloud = cv2.GaussianBlur(fbm2(51, 5, 2, aspect=0.35), (0, 0), 12)
moor = fbm2(61, 6, 6)
bush = fbm2(71, 6, 5)

# hedgerows across the fields: gently curving lines in the mid band
hedges = []
for i in range(9):
    y0 = H * (0.58 + 0.035 * i + G.uniform(-0.01, 0.01))
    k = G.uniform(-0.05, 0.05); ph = G.uniform(0, 6)
    hedges.append((y0, k, ph))
trees = [(G.uniform(0, W), None, G.uniform(5, 13)) for _ in range(46)]
houses = [(G.uniform(W * 0.08, W * 0.92), G.uniform(0.6, 0.71)) for _ in range(7)]
road_lights = sorted(G.uniform(0, W, 22))
pylons = [W * 0.18, W * 0.47, W * 0.79]

SCENES = {
    #            sky top           horizon          haze             far              mid               near            light      mist  night
    "dawn":  dict(sky=(205, 192, 206), hor=(243, 216, 196), haze=(226, 214, 216), far=(160, 156, 176), mid=(118, 132, 118), near=(64, 72, 66), lamp=0.0, mist=0.85, night=0.0, win=0.25),
    "day":   dict(sky=(190, 199, 199), hor=(224, 229, 226), haze=(208, 214, 212), far=(150, 163, 162), mid=(110, 126, 104), near=(58, 70, 56), lamp=0.0, mist=0.45, night=0.0, win=0.0),
    "dusk":  dict(sky=(86, 98, 132), hor=(236, 168, 120), haze=(160, 140, 150), far=(98, 100, 126), mid=(66, 72, 82), near=(32, 36, 40), lamp=0.7, mist=0.3, night=0.45, win=0.9),
    "night": dict(sky=(18, 24, 36), hor=(78, 58, 44), haze=(52, 46, 46), far=(22, 26, 36), mid=(20, 24, 28), near=(10, 13, 14), lamp=1.0, mist=0.2, night=1.0, win=1.0),
}


def col(c): return np.array(c[::-1], np.float32) / 255.0   # RGB -> BGR float


def c4(rgb, a=1.0): return tuple(float(v) for v in rgb) + (float(a),)


def mix(a, b, t): return a * (1 - t) + b * t


def disc_kernel(r):
    k = np.zeros((2 * r + 1, 2 * r + 1), np.float32)
    cv2.circle(k, (r, r), r, 1.0, -1, cv2.LINE_AA)
    return k / k.sum()


def defocus(rgba, r):
    """Lens-like defocus on premultiplied colour so edges don't halo."""
    a = rgba[..., 3:4]
    pm = np.concatenate([rgba[..., :3] * a, a], -1)
    k = disc_kernel(r)
    out = cv2.filter2D(pm, -1, k, borderType=cv2.BORDER_REFLECT)
    al = np.clip(out[..., 3:4], 1e-4, 1)
    return np.concatenate([out[..., :3] / al, out[..., 3:4]], -1)


def bokeh(canvas, x, y, r, c, gain):
    """Additive defocused light: a flat disc with a slightly brighter rim (like a real lens)."""
    pad = r + 3
    x0, y0 = int(x) - pad, int(y) - pad
    if x0 < -pad * 2 or y0 < -pad * 2 or x0 > W or y0 > H: return
    sz = 2 * pad + 1
    m = np.zeros((sz, sz), np.float32)
    cv2.circle(m, (pad, pad), r, 1.0, -1, cv2.LINE_AA)
    rim = np.zeros_like(m); cv2.circle(rim, (pad, pad), max(1, r - 1), 1.0, max(1, r // 5), cv2.LINE_AA)
    m = cv2.GaussianBlur(m * 0.75 + rim * 0.35, (0, 0), 0.8)
    xa, ya = max(0, x0), max(0, y0); xb, yb = min(W, x0 + sz), min(H, y0 + sz)
    if xb <= xa or yb <= ya: return
    sub = m[ya - y0:yb - y0, xa - x0:xb - x0, None]
    canvas[ya:yb, xa:xb, :3] += sub * col(c) * gain
    canvas[ya:yb, xa:xb, 3:4] = np.maximum(canvas[ya:yb, xa:xb, 3:4], np.clip(sub * 1.4, 0, 1))


def build(name, s):
    night = s["night"]
    sky_top, hor, haze = col(s["sky"]), col(s["hor"]), col(s["haze"])
    # ---- sky ----
    t = np.clip(yy / (H * 0.5), 0, 1)[..., None] ** 1.6
    sky = mix(sky_top, hor, t)
    cl = np.clip((cloud - 0.45) * 2.2, 0, 1)[..., None] * (1 - t * 0.6)
    cloud_col = mix(mix(sky_top, hor, 0.5) * 1.06, sky_top * 0.8, night)
    sky = mix(sky, cloud_col, cl * (0.55 if name != "night" else 0.35))
    if name == "night":   # sodium glow from the city behind the hill
        glow = np.exp(-((yy - H * 0.45) / (H * 0.12)) ** 2)[..., None]
        sky += glow * col((70, 44, 22))
    sky_l = np.concatenate([sky, np.ones((H, W, 1), np.float32)], -1)

    # ---- far hills (two ridges, aerial perspective) ----
    farc = col(s["far"])
    a1 = (yy > far_ridge[None, :]).astype(np.float32)
    a2 = (yy > far_ridge2[None, :]).astype(np.float32)
    tex = (moor - 0.5)[..., None] * 0.12 * (1 - night * 0.7)
    far = mix(haze, farc, 0.55) * (1 + tex)
    far = mix(far, farc * 0.92 * (1 + tex), a2[..., None])
    # pylons on the far ridge (thin, hazy)
    far_l = np.concatenate([far, a1[..., None]], -1)
    for px in pylons:
        top = far_ridge[int(px)] - H * 0.05
        base = far_ridge2[int(px)] + 4
        cv2.line(far_l, (int(px), int(top)), (int(px - 6), int(base)), c4(farc * 0.8), 1, cv2.LINE_AA)
        cv2.line(far_l, (int(px), int(top)), (int(px + 6), int(base)), c4(farc * 0.8), 1, cv2.LINE_AA)
        cv2.line(far_l, (int(px - 7), int(top + 8)), (int(px + 7), int(top + 8)), c4(farc * 0.8), 1, cv2.LINE_AA)
    # mist sitting in the valley in front of the hills
    mist = np.clip(1 - np.abs(yy - H * 0.52) / (H * 0.06), 0, 1)[..., None] * s["mist"]
    far_l[..., :3] = mix(far_l[..., :3], haze, mist * a1[..., None] * 0.8)

    # ---- mid: patchwork fields, hedgerows, trees, houses ----
    midc = col(s["mid"])
    am = (yy > mid_top[None, :]).astype(np.float32)
    patch = (np.floor(field_noise * 6) / 6 - 0.5)
    shade = 1 + patch[..., None] * 0.22 * (1 - night * 0.8)
    depth = np.clip((yy - H * 0.56) / (H * 0.3), 0, 1)[..., None]
    mid = mix(mix(haze, midc, 0.6), midc, depth) * shade
    mid_l = np.concatenate([mid, am[..., None]], -1)
    dark = midc * 0.55
    for (y0, k, ph) in hedges:
        ys = (y0 + k * (xx[0] - W / 2) + 4 * np.sin(xx[0] / 60 + ph)).astype(np.int32)
        pts = np.stack([xx[0].astype(np.int32), ys], -1).reshape(-1, 1, 2)
        th = max(1, int(1 + (y0 / H - 0.58) * 10))
        hl = np.zeros((H, W), np.float32)
        cv2.polylines(hl, [pts], False, 1.0, th, cv2.LINE_AA)
        hl *= np.clip((bush - 0.35) * 3, 0, 1) * 0.55
        mid_l[..., :3] = mix(mid_l[..., :3], dark, hl[..., None])
    clumps = np.zeros((H, W), np.float32)
    for (y0, k, ph) in hedges[:6]:
        ys = y0 + k * (xx[0] - W / 2) + 4 * np.sin(xx[0] / 60 + ph)
        band = np.exp(-((yy - ys[None, :] + 4) / (3 + (y0 / H - 0.56) * 30)) ** 2)
        clumps = np.maximum(clumps, band * np.clip((moor - 0.52) * 5, 0, 1))
    clumps = np.clip(cv2.GaussianBlur(clumps, (0, 0), 2) * 1.6, 0, 1) * am
    mid_l[..., :3] = mix(mid_l[..., :3], midc * 0.62, clumps[..., None] * 0.5)
    for (hx, hy) in houses:
        y = int(H * hy); w = int(16 + (hy - 0.6) * 140); h = int(w * 0.55)
        wall = mix(haze, col((160, 150, 140)), 0.5) * (1 - night * 0.85)
        cv2.rectangle(mid_l, (int(hx), y), (int(hx + w), y + h), c4(wall), -1)
        roof = np.array([[hx - 2, y], [hx + w + 2, y], [hx + w * 0.5, y - h * 0.6]], np.int32)
        cv2.fillPoly(mid_l, [roof], c4(midc * 0.5), cv2.LINE_AA)
    mist2 = np.clip(1 - np.abs(yy - H * 0.6) / (H * 0.05), 0, 1)[..., None] * s["mist"] * 0.6
    mid_l[..., :3] = mix(mid_l[..., :3], haze, mist2)

    # ---- near: wet garden hedge and shrubs, lamp post ----
    nearc = col(s["near"])
    an = np.clip((yy - near_top[None, :] + (bush - 0.5) * 40) / 3, 0, 1)
    near = nearc * (1 + (bush[..., None] - 0.5) * 0.5 * (1 - night * 0.6))
    near_l = np.concatenate([near, an[..., None]], -1)
    lx = int(W * 0.83)
    cv2.line(near_l, (lx, int(H * 0.62)), (lx, H), c4(nearc * 0.6), 5, cv2.LINE_AA)

    # ---- defocus (focus is on the glass) ----
    sky_l = defocus(sky_l, 7)
    far_l = defocus(far_l, 9)
    mid_l = defocus(mid_l, 11)
    near_l = defocus(near_l, 15)

    # ---- lights as bokeh, after defocus (they are point sources) ----
    lit = s["win"]
    if lit > 0:
        for (hx, hy) in houses:
            y = H * hy; w = 16 + (hy - 0.6) * 140
            for j in range(2):
                bokeh(mid_l, hx + w * (0.3 + 0.4 * j), y + w * 0.3, 10, (255, 196, 120), 0.45 * lit)
    if s["lamp"] > 0:
        for i, rx in enumerate(road_lights):
            ry = H * 0.645 + 6 * np.sin(rx / 50)
            c = (255, 170, 80) if i % 3 else (235, 240, 255)
            bokeh(mid_l, rx, ry, 9 + 2 * (i % 3), c, 0.42 * s["lamp"])
        # the lamp post's own head: big sodium disc
        bokeh(near_l, lx - 8, H * 0.615, 34, (255, 178, 90), 0.9 * s["lamp"])
        if name == "night":
            for _ in range(28):   # distant lights on the far hill
                fx = G.uniform(0, W); fy = far_ridge2[int(fx)] + G.uniform(4, 30)
                bokeh(far_l, fx, fy, 6, (255, 210, 150), 0.3)

    layers = dict(sky=sky_l, far=far_l, mid=mid_l, near=near_l)
    flat = sky_l[..., :3].copy()
    for k in ("far", "mid", "near"):
        L = layers[k]; a = L[..., 3:4]; flat = flat * (1 - a) + L[..., :3] * a
    grain = (np.random.default_rng(7).random((H, W, 1)).astype(np.float32) - 0.5) * 0.02
    for k, L in layers.items():
        rgb = np.clip(L[..., :3] + grain, 0, 1)
        a = np.clip(L[..., 3:4], 0, 1)
        img = (np.concatenate([rgb, a], -1) * 255 + 0.5).astype(np.uint8)
        if k == "sky":
            cv2.imwrite(f"{OUT}/{name}-{k}.webp", img[..., :3], [cv2.IMWRITE_WEBP_QUALITY, 82])
        else:
            cv2.imwrite(f"{OUT}/{name}-{k}.webp", img, [cv2.IMWRITE_WEBP_QUALITY, 82])
    cv2.imwrite(f"{OUT}/{name}-flat.webp", (np.clip(flat + grain, 0, 1) * 255 + .5).astype(np.uint8), [cv2.IMWRITE_WEBP_QUALITY, 80])


for name, s in SCENES.items():
    build(name, s)
    print("built", name)
