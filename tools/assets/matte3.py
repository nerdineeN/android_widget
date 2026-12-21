import cv2, numpy as np
from pymatting import estimate_alpha_cf, estimate_foreground_ml
O = cv2.imread('/tmp/work/art.png'); R = 790
s = cv2.imread('/tmp/kf/orig_sky.png', 0).astype(np.float32) / 255
o = O[:R].astype(int); b, g, r = o[..., 0], o[..., 1], o[..., 2]
yy, xx = np.mgrid[0:R, 0:o.shape[1]]
# open blue night sky around the lamp (not the purple wisteria, not the mountains below)
navy = (b - r > 28) & (b - g > 8) & (g > r) & (r < 110) & ((b + g + r) / 3 < 160) & (xx > 120) & (xx < 360) & (yy > 600) \
       & (yy < np.where(xx < 235, 726, 690))
navy = cv2.morphologyEx(navy.astype(np.uint8), cv2.MORPH_OPEN, np.ones((3, 3), np.uint8))
k = np.ones((3, 3), np.uint8)
sky_def = cv2.erode((s > 0.9).astype(np.uint8), k, iterations=5) | cv2.erode(navy, k, iterations=1)
land_def = cv2.erode((s < 0.1).astype(np.uint8), k, iterations=4) & (cv2.dilate(navy, k, iterations=3) == 0)
tri = np.full(s.shape, 0.5); tri[sky_def > 0] = 0; tri[land_def > 0] = 1
# Spires in front of the painted moon: the moon (cream and lavender, and its pale halo) is sky,
# the dark slate stone and the gold windows are castle.
lum = (b + g + r) / 3
dm = np.hypot(xx - 657, yy - 304)
inmoon = (dm < 149 + 28) & (xx > 560)
moonish = inmoon & (((lum > 125) & (b > 115)) | ((dm > 146) & (lum > 85) & (b > r + 5)))
stone = inmoon & (lum < 105) & ~moonish
moonish = cv2.erode(moonish.astype(np.uint8), k, iterations=1) > 0
stone = cv2.erode(stone.astype(np.uint8), k, iterations=1) > 0
tri[inmoon] = 0.5
tri[moonish] = 0; tri[stone & (s < 0.5)] = 1
cv2.imwrite('/tmp/kf2/tri3.png', (tri * 255).astype(np.uint8))
img = (O[:R, :, ::-1] / 255.0).copy()
a = estimate_alpha_cf(img, tri, laplacian_kwargs={"epsilon": 1e-6}).clip(0, 1)
# firm up the edge: drop faint haze, keep a ~1px anti-aliased rim
a = np.clip((a - 0.22) / 0.56, 0, 1); a = a * a * (3 - 2 * a)
F, B = estimate_foreground_ml(img, a, return_background=True)
# only use the new edge on the castle and the lamp; the wisteria was already crisp
def ramp(v, a0, a1): return np.clip((v - a0) / (a1 - a0), 0, 1)
w = np.maximum(ramp(xx, 560, 600) * ramp(yy, 90, 120), ramp(xx, 110, 140) * (1 - ramp(xx, 340, 370)) * ramp(yy, 610, 640))
w = w.astype(np.float32)
old = 1 - s
a = w * a + (1 - w) * old
# distant hazy mountains by the lamp are land: fade the sky out softly above them (no hard line)
y0 = 728 - 38 * ramp(xx, 200, 270)          # horizon line, lower next to the lamp, no steps
floor = np.clip((yy - y0) / 60.0, 0, 1) * (1 - ramp(xx, 540, 560))
a = np.maximum(a, floor)
F = F * (1 - floor[..., None]) + img * floor[..., None]   # real painting colours there, not the matte's guess
F = w[..., None] * F + (1 - w[..., None]) * img
np.save('/tmp/kf2/w.npy', w)
np.save('/tmp/kf2/alpha.npy', a.astype(np.float32))
np.save('/tmp/kf2/F.npy', (F[..., ::-1] * 255).astype(np.float32))
np.save('/tmp/kf2/B.npy', (B[..., ::-1] * 255).astype(np.float32))
cv2.imwrite('/tmp/kf2/navy.png', navy * 255)
