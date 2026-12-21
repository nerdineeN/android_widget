import sys, cv2, numpy as np
sys.path.insert(0, '/tmp/ns')
from cfg import CFG
from pymatting import estimate_foreground_ml
name = sys.argv[1]; C = CFG[name]
O = cv2.imread(f'/tmp/new/{name}.png'); H, W = O.shape[:2]; R = C['R']
a = np.load(f'/tmp/ns/{name}_alpha.npy')
yy, xx = np.mgrid[0:H, 0:W]
# 1. take the painted moon and sun out of the sky
clean = O.copy()
for cx, cy, r, kind in C['discs']:
    rr = r * (1.5 if kind == 'moon' else 1.5)
    hole = (((xx - cx) ** 2 + (yy - cy) ** 2 <= rr ** 2) & (a > 0.25)).astype(np.uint8) * 255
    if name == 'neon':
        # the moon's glow is wide here; clear it all, up to the towers
        hole = (((xx - cx) ** 2 + (yy - cy) ** 2 <= (r * 1.75) ** 2) & (((xx < 772) & (yy < 322)) | (a > 0.6))).astype(np.uint8) * 255
        a[hole > 0] = np.maximum(a[hole > 0], 1.0)
        np.save(f'/tmp/ns/{name}_alpha.npy', a)
    if not hole.any(): continue
    y0, y1 = int(max(0, cy - 1.8 * r - 4)), int(min(H, cy + 1.8 * r + 4)); x0, x1 = 0, W
    sub = clean[y0:y1, x0:x1]; hs = hole[y0:y1, x0:x1]
    valid = (a[y0:y1] > 0.6) & (hs == 0)
    fill = sub.astype(np.float32).copy()
    idx = np.arange(W)
    for j in range(sub.shape[0]):
        hrow = hs[j] > 0
        if not hrow.any(): continue
        v = valid[j]
        if not v.any(): fill[j][hrow] = fill[j - 1][hrow] if j else fill[j][hrow]; continue
        left = np.maximum.accumulate(np.where(v, idx, -1))
        right = np.minimum.accumulate(np.where(v, idx, W)[::-1])[::-1]
        for x in np.where(hrow)[0]:
            l, r_ = left[x], right[x]
            # average a few sky pixels just outside, so one star doesn't streak
            cl = sub[j, max(0, l - 4):l + 1].mean(0) if l >= 0 else None
            cr = sub[j, r_:min(W, r_ + 5)].mean(0) if r_ < W else None
            if name == 'neon' and cl is not None: fill[j, x] = cl
            elif cl is None: fill[j, x] = cr
            elif cr is None: fill[j, x] = cl
            else:
                t = (x - l) / max(1, r_ - l); fill[j, x] = cl * (1 - t) + cr * t
    fill = cv2.GaussianBlur(fill, (0, 0), 2.5)
    rng = np.random.default_rng(1)
    fill += rng.normal(0, 4, fill.shape).astype(np.float32)
    m = cv2.GaussianBlur(hs.astype(np.float32) / 255, (0, 0), 3)[..., None]
    sub[:] = np.clip(sub * (1 - m) + fill * m, 0, 255).astype(np.uint8)
# 2. decontaminate land edges against the sky
F = estimate_foreground_ml(clean[:R, :, ::-1].astype(np.float64) / 255, a[:R])[:, :, ::-1] * 255
Oc = clean.astype(np.float32).copy(); Oc[:R] = np.where((a[:R] > 0.01)[..., None], F, clean[:R])
labc = cv2.cvtColor(np.clip(Oc, 0, 255).astype(np.uint8), cv2.COLOR_BGR2LAB).astype(np.float32)
lab = cv2.cvtColor(clean, cv2.COLOR_BGR2LAB).astype(np.float32)
# 3. lights that keep glowing: warm flames and windows; neon signs too in the neon city
b_, g_, r_ = [O[..., i].astype(np.float32) for i in range(3)]
lum = 0.3 * r_ + 0.59 * g_ + 0.11 * b_
warm = np.maximum(np.clip((lum - 150) / 60, 0, 1) * np.clip((r_ - b_ - 50) / 50, 0, 1), np.clip((lum - 200) / 35, 0, 1))
if name == 'neon':
    hsv = cv2.cvtColor(O, cv2.COLOR_BGR2HSV).astype(np.float32)
    warm = np.maximum(warm, np.clip((hsv[..., 2] - 150) / 60, 0, 1) * np.clip((hsv[..., 1] - 90) / 80, 0, 1))
warm *= (1 - a); warm[(yy < R) & (a > 0.02)] = 0
warm = cv2.GaussianBlur(warm, (0, 0), 1.5)
np.save(f'/tmp/ns/{name}_warm.npy', warm)
blurL = cv2.GaussianBlur(lab, (0, 0), 28); detail = lab - blurL
top_y = 0
def grad(top, mid, hor, hy):
    t = np.clip((yy[:, :1] - 20) / max(1, hy - 20), 0, 1)
    top, mid, hor = [np.array(cv2.cvtColor(np.uint8([[c[::-1]]]), cv2.COLOR_BGR2LAB)[0, 0], np.float32) for c in (top, mid, hor)]
    g = np.where(t < 0.55, top + (mid - top) * (t / 0.55), mid + (hor - mid) * ((t - 0.55) / 0.45))
    return np.repeat(g[:, None, :], W, 1)
looks = {
  'night':   (((10, 12, 34), (24, 28, 66), (52, 50, 104)), (0.35, 0.25), (0.36, 0), (0.55, -2), (0.45, -16), 1.0),
  'morning': (((110, 150, 215), (190, 195, 225), (246, 206, 190)), (0.85, 0.35), (1.0, 6), (0.75, 0), (0.72, 0), 0.35),
  'midday':  (((44, 112, 218), (110, 165, 235), (178, 210, 240)), (0.9, 0.25), (1.08, 10), (0.6, 0), (0.62, 2), 0.2),
}
if name == 'wasteland':
    looks['night'] = (((14, 8, 16), (34, 16, 26), (80, 34, 38)), (0.35, 0.3), (0.38, 0), (0.7, 2), (0.55, -8), 1.0)
    looks['morning'] = (((120, 110, 125), (185, 150, 140), (235, 180, 140)), (0.85, 0.35), (1.0, 6), (0.8, 0), (0.8, 2), 0.4)
    looks['midday'] = (((125, 125, 140), (175, 160, 155), (215, 190, 165)), (0.9, 0.3), (1.06, 8), (0.65, 0), (0.7, 4), 0.25)
if name == 'neon':
    looks['night'] = None   # the painting already is night
    looks['morning'] = (((70, 90, 150), (150, 140, 190), (235, 170, 190)), (0.8, 0.35), (0.85, 4), (0.85, 0), (0.85, 0), 0.8)
    looks['midday'] = (((70, 120, 190), (120, 160, 210), (175, 195, 215)), (0.85, 0.3), (0.95, 8), (0.7, 0), (0.75, 4), 0.6)
hy = C['R'] - 40
for lname, L in looks.items():
    if L is None:
        cv2.imwrite(f'/tmp/ns/{name}_night.png', np.clip(Oc, 0, 255).astype(np.uint8)); continue
    g, kd, Lm, am, bm, keep = L
    sky = grad(*g, hy)
    sky[..., 0] += detail[..., 0] * kd[0]; sky[..., 1:] += detail[..., 1:] * kd[1]
    if lname != 'night':
        cl = np.clip(detail[..., 0] / 25, 0, 1)[..., None]
        sky = sky * (1 - cl * 0.5) + np.array([250, 128, 128 if lname == 'midday' else 136], np.float32) * cl * 0.5
    land = labc.copy()
    land[..., 0] = land[..., 0] * Lm[0] + Lm[1]
    land[..., 1] = (land[..., 1] - 128) * am[0] + 128 + am[1]
    land[..., 2] = (land[..., 2] - 128) * bm[0] + 128 + bm[1]
    out = cv2.cvtColor(np.clip(land, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
    skyb = cv2.cvtColor(np.clip(sky, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
    out = out * (1 - a[..., None]) + skyb * a[..., None]
    w = warm[..., None] * keep
    out = out * (1 - w) + clean.astype(np.float32) * w
    cv2.imwrite(f'/tmp/ns/{name}_{lname}.png', np.clip(out, 0, 255).astype(np.uint8))
if name == 'neon':
    # daytime in the neon city: the same painting, a touch lighter and hazier, no new sky
    for lname, lift, sat in [('morning', 1.12, 0.85), ('midday', 1.2, 0.78)]:
        lab2 = cv2.cvtColor(np.clip(Oc, 0, 255).astype(np.uint8), cv2.COLOR_BGR2LAB).astype(np.float32)
        lab2[..., 0] = np.clip(lab2[..., 0] * lift + 8, 0, 255)
        lab2[..., 1:] = (lab2[..., 1:] - 128) * sat + 128
        out = cv2.cvtColor(lab2.astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
        w = warm[..., None]
        out = out * (1 - w) + clean.astype(np.float32) * w
        cv2.imwrite(f'/tmp/ns/{name}_{lname}.png', np.clip(out, 0, 255).astype(np.uint8))
    # dusk: the night painting with a purple-pink sky low down
    g = ((30, 24, 70), (110, 50, 120), (230, 110, 140)); sky = grad(*g, hy)
    # only fine detail (the stars): the broad shapes behind the sky are hazy towers, not clouds
    fine = lab - cv2.GaussianBlur(lab, (0, 0), 2.5)
    zone = np.zeros((H, W), np.float32); zone[330:, 252:] = 1; zone[:360, :600] = 0
    zone = cv2.GaussianBlur(zone, (0, 0), 6)
    sky[..., 0] += detail[..., 0] * 0.6 * (1 - zone) + np.maximum(fine[..., 0], 0) * 0.8 * zone
    sky[..., 1:] += detail[..., 1:] * 0.35 * (1 - zone[..., None])
    skyb = cv2.cvtColor(np.clip(sky, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
    out = Oc * (1 - a[..., None]) + skyb * a[..., None]
    # Dusk haze: the far, unlit towers take on the sky's colour (air between us and them),
    # most of all where Melissa marked them, so dim navy shapes don't sit against a pink sky.
    lum0 = cv2.cvtColor(np.clip(Oc, 0, 255).astype(np.uint8), cv2.COLOR_BGR2GRAY).astype(np.float32)
    dim = np.clip((110 - lum0) / 50, 0, 1) * (1 - warm)
    hz = dim * 0.45
    if C.get('haze_marks'):
        mk = np.load(C['haze_marks']).astype(np.float32)
        mk = cv2.GaussianBlur(cv2.dilate(mk, np.ones((25, 25), np.uint8)), (0, 0), 10)
        hz = np.maximum(hz, dim * np.clip(mk * 1.5, 0, 0.8))
    far = np.clip((C['R'] - yy) / 60, 0, 1) * np.clip((xx - 250) / 20, 0, 1)
    hz *= far * (1 - a)
    hz = cv2.GaussianBlur(hz, (0, 0), 1.2)
    labo = cv2.cvtColor(np.clip(out, 0, 255).astype(np.uint8), cv2.COLOR_BGR2LAB).astype(np.float32)
    labs = cv2.cvtColor(skyb.astype(np.uint8), cv2.COLOR_BGR2LAB).astype(np.float32)
    tint = labs.copy(); tint[..., 0] = labo[..., 0] * 0.55 + labs[..., 0] * 0.45
    tint = cv2.cvtColor(np.clip(tint, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
    out = out * (1 - hz[..., None]) + tint * hz[..., None]
    cv2.imwrite(f'/tmp/ns/{name}_sunset.png', np.clip(out, 0, 255).astype(np.uint8))
else:
    cv2.imwrite(f'/tmp/ns/{name}_sunset.png', np.clip(Oc, 0, 255).astype(np.uint8))
row = [cv2.resize(cv2.imread(f'/tmp/ns/{name}_{n}.png'), (240, 426), interpolation=cv2.INTER_AREA) for n in ['night', 'morning', 'midday', 'sunset']]
cv2.imwrite(f'/tmp/ns/{name}_all.png', np.hstack(row))
