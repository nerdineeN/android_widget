# Snap a traced sky mask to the real tower edges: GrabCut in a band around the trace, then matting.
import sys, cv2, numpy as np
sys.path.insert(0, '/tmp/ns')
from pymatting import estimate_alpha_cf
name = sys.argv[1]; band = int(sys.argv[2]) if len(sys.argv) > 2 else 10
O = cv2.imread(f'/tmp/new/{name}.png'); H, W = O.shape[:2]
a0 = np.load(f'/tmp/ns/{name}_alpha.npy')
R = int(np.max(np.where(a0.max(1) > 0)[0])) + band + 4
b = (a0[:R] > 0.85).astype(np.uint8)
k = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * band + 1, 2 * band + 1))
sure_sky = cv2.erode(b, k); sure_fg = cv2.erode(1 - b, k)
# blossoms, cables and cars stay foreground whatever GrabCut thinks
Ob = O[:R].astype(np.int32); bb, gg, rr = Ob[..., 0], Ob[..., 1], Ob[..., 2]
lum = 0.3 * rr + 0.59 * gg + 0.11 * bb
lumf = lum.astype(np.float32)
dark_line = (lumf < cv2.GaussianBlur(lumf, (0, 0), 3) - 9) & (lumf < 34)     # spires and tower outlines
protect = ((rr > 140) & (rr - gg > 60)) | (lum > 140) | dark_line
gc = np.full(b.shape, cv2.GC_PR_BGD, np.uint8)
gc[b > 0] = cv2.GC_PR_FGD
gc[sure_sky > 0] = cv2.GC_FGD; gc[sure_fg > 0] = cv2.GC_BGD
gc[(b == 0) & (sure_fg == 0) & protect] = cv2.GC_BGD
gc[(b > 0) & protect & (cv2.dilate(1 - b, np.ones((5, 5), np.uint8)) > 0)] = cv2.GC_PR_BGD
gc[(sure_sky == 0) & dark_line & (cv2.dilate(1 - b, k) > 0)] = cv2.GC_BGD
bgd = np.zeros((1, 65)); fgd = np.zeros((1, 65))
cv2.grabCut(np.ascontiguousarray(O[:R]), gc, None, bgd, fgd, 5, cv2.GC_INIT_WITH_MASK)
s = ((gc == cv2.GC_FGD) | (gc == cv2.GC_PR_FGD)).astype(np.uint8)
s &= cv2.dilate(b, k)                     # never wander far from the trace
s |= b & ~((gc == cv2.GC_BGD) & (sure_sky == 0))   # trace sky stays, minus dark spire lines
s = cv2.morphologyEx(s, cv2.MORPH_OPEN, np.ones((2, 2), np.uint8))
# keep only sky connected to the big sky; fill specks (stars) inside it
n, lbl, st, _ = cv2.connectedComponentsWithStats(s, 8)
keep = np.zeros_like(s)
for i in range(1, n):
    if st[i, cv2.CC_STAT_AREA] >= 60: keep[lbl == i] = 1
nf, lf, sf, _ = cv2.connectedComponentsWithStats(1 - keep, 8)
for i in range(1, nf):
    if sf[i, cv2.CC_STAT_AREA] < 40: keep[lf == i] = 1
tri = np.full(keep.shape, 0.5); k3 = np.ones((3, 3), np.uint8)
tri[cv2.erode(keep, k3, iterations=1) > 0] = 1; tri[cv2.erode(1 - keep, k3, iterations=1) > 0] = 0
a = np.clip(estimate_alpha_cf(O[:R, :, ::-1].astype(np.float64) / 255, tri), 0, 1)
a[a < 0.04] = 0; a[a > 0.96] = 1
# the old soft fades (city haze) still apply
# keep the traced matte everywhere except near sky that GrabCut added
added = cv2.dilate(((keep > 0) & (b == 0)).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0
removed = cv2.dilate(((keep == 0) & (b > 0)).astype(np.uint8), np.ones((3, 3), np.uint8)) > 0
a = np.where(added | removed, a, a0[:R])
zone = np.load(f'/tmp/ns/{name}_refine_zone.npy')[:R] if __import__('os').path.exists(f'/tmp/ns/{name}_refine_zone.npy') else np.ones_like(a, bool)
a = np.where(zone, a, a0[:R])
full = np.zeros((H, W), np.float32); full[:R] = a
np.save(f'/tmp/ns/{name}_alpha.npy', full)
v = (O[:R] * (1 - a[..., None]) + np.array([60, 255, 60]) * a[..., None]).astype(np.uint8)
cv2.imwrite(f'/tmp/ns/edge_{name}.png', v)
print('changed px', int(np.abs((a > 0.5).astype(int) - b).sum()))
# little floating bits of tower left inside the sky become sky
fg = (full < 0.5).astype(np.uint8)
n, lbl, st, _ = cv2.connectedComponentsWithStats(fg, 8)
for i in range(1, n):
    if st[i, cv2.CC_STAT_AREA] < 45: full[lbl == i] = 1.0
np.save(f'/tmp/ns/{name}_alpha.npy', full)
