import cv2, numpy as np
from pymatting import estimate_foreground_ml
O = cv2.imread('/tmp/porch/art.png'); H, W = O.shape[:2]
a = np.load('/tmp/porch/alpha_sky.npy')
R = 700
# Clean the land's edge colour so a new sky doesn't show an orange fringe.
F = estimate_foreground_ml(O[:R, :, ::-1].astype(np.float64) / 255, a[:R])[:, :, ::-1] * 255
Oc = O.astype(np.float32).copy(); Oc[:R] = np.where((a[:R] > 0.01)[..., None], F, O[:R])
lab = cv2.cvtColor(O, cv2.COLOR_BGR2LAB).astype(np.float32)
labc = cv2.cvtColor(np.clip(Oc, 0, 255).astype(np.uint8), cv2.COLOR_BGR2LAB).astype(np.float32)
yy, xx = np.mgrid[0:H, 0:W]
# lights: warm, bright glass/flames
b_, g_, r_ = [O[..., i].astype(np.float32) for i in range(3)]
lum = 0.3 * r_ + 0.59 * g_ + 0.11 * b_
warm = np.maximum(np.clip((lum - 150) / 60, 0, 1) * np.clip((r_ - b_ - 50) / 50, 0, 1), np.clip((lum - 195) / 30, 0, 1)) * (1 - a)
warm[(yy < 700) & (a > 0.02)] = 0
warm = cv2.GaussianBlur(warm, (0, 0), 1.5)
np.save('/tmp/porch/warm.npy', warm)
# sky: keep the porch's own clouds, swap the colours
skyMask = a
blurL = cv2.GaussianBlur(lab, (0, 0), 28)
detail = lab - blurL
def grad(top, mid, hor):
    t = np.clip((yy[:, :1] - 60) / 560.0, 0, 1)
    top, mid, hor = [np.array(cv2.cvtColor(np.uint8([[c[::-1]]]), cv2.COLOR_BGR2LAB)[0, 0], np.float32) for c in (top, mid, hor)]
    g = np.where(t < 0.55, top + (mid - top) * (t / 0.55), mid + (hor - mid) * ((t - 0.55) / 0.45))
    return np.repeat(g[:, None, :], W, 1)[:, :, :]
looks = {
  # name: sky gradient (rgb top, mid, horizon), detail gains (L, ab), land L mul/add, a mul/add, b mul/add, lights keep
  'night':   (((10, 12, 34), (24, 28, 66), (52, 50, 104)), (0.35, 0.25), (0.36, 0), (0.55, -2), (0.45, -16), 1.0),
  'morning': (((110, 150, 215), (190, 195, 225), (246, 206, 190)), (0.85, 0.35), (1.0, 6), (0.75, 0), (0.72, 0), 0.35),
  'midday':  (((44, 112, 218), (110, 165, 235), (178, 210, 240)), (0.9, 0.25), (1.08, 10), (0.6, 0), (0.62, 2), 0.2),
}
for name, (g, kd, Lm, am, bm, keep) in looks.items():
    G = grad(*g).reshape(H, W, 3)
    sky = G.copy()
    sky[..., 0] += detail[..., 0] * kd[0]
    sky[..., 1:] += detail[..., 1:] * kd[1]
    if name != 'night':
        # clouds catch the light: bright detail goes whiter
        cl = np.clip(detail[..., 0] / 25, 0, 1)[..., None]
        sky = sky * (1 - cl * 0.5) + np.array([250, 128, 128 if name == 'midday' else 136], np.float32) * cl * 0.5
    land = labc.copy()
    land[..., 0] = land[..., 0] * Lm[0] + Lm[1]
    land[..., 1] = (land[..., 1] - 128) * am[0] + 128 + am[1]
    land[..., 2] = (land[..., 2] - 128) * bm[0] + 128 + bm[1]
    out = cv2.cvtColor(np.clip(land, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
    skyb = cv2.cvtColor(np.clip(sky, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR).astype(np.float32)
    out = out * (1 - skyMask[..., None]) + skyb * skyMask[..., None]
    w = warm[..., None] * keep
    out = out * (1 - w) + O.astype(np.float32) * w
    cv2.imwrite(f'/tmp/porch/porch_{name}.png', np.clip(out, 0, 255).astype(np.uint8))
cv2.imwrite('/tmp/porch/porch_sunset.png', np.clip(Oc, 0, 255).astype(np.uint8))
row = [cv2.resize(cv2.imread(f'/tmp/porch/porch_{n}.png'), (360, 640), interpolation=cv2.INTER_AREA) for n in ['night', 'morning', 'midday', 'sunset']]
cv2.imwrite('/tmp/porch/all.png', np.hstack(row))
