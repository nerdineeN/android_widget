import sys, cv2, numpy as np
sys.path.insert(0, '/tmp/ns')
from cfg import CFG
from sklearn.ensemble import RandomForestClassifier
from pymatting import estimate_alpha_cf
name = sys.argv[1]; C = CFG[name]

def skyline_bottom(C):
    # per-column lowest sky row: a saved outline (.npy) or a traced polyline plus thin spires
    if isinstance(C['bottom'], str): return np.load(C['bottom'])
    pts = np.array(C['bottom'], np.float32)
    bot = np.interp(np.arange(W), pts[:, 0], pts[:, 1])
    for sx, hw, tip in C.get('spires', []):
        x0, x1 = int(round(sx - hw)), int(round(sx + hw)) + 1
        bot[x0:x1] = np.minimum(bot[x0:x1], tip)
    return bot
O = cv2.imread(f'/tmp/new/{name}.png'); H, W = O.shape[:2]; R = C['R']
lab = cv2.cvtColor(O, cv2.COLOR_BGR2LAB).astype(np.float32)
yy, xx = np.mgrid[0:H, 0:W]
b2 = cv2.GaussianBlur(lab, (0, 0), 2); b6 = cv2.GaussianBlur(lab, (0, 0), 6)
L = lab[..., 0]
sd = np.sqrt(np.maximum(cv2.GaussianBlur(L * L, (0, 0), 3) - cv2.GaussianBlur(L, (0, 0), 3) ** 2, 0))
feat = np.dstack([lab, b2, b6, sd[..., None], yy[..., None] * C.get('yw', 1 / 30.0)]).astype(np.float32)
F = feat[:R].reshape(-1, feat.shape[2])
def boxes(lst):
    m = np.zeros((R, W), bool)
    for x0, y0, x1, y1 in lst: m[y0:y1, x0:x1] = True
    return m
skyS, fgS = boxes(C['sky']), boxes(C['fg'])
fgS[R - 12:] = True
rng = np.random.default_rng(0)
def train(sm, fm, n=30000):
    si = np.flatnonzero(sm.ravel()); fi = np.flatnonzero(fm.ravel())
    si = rng.choice(si, min(n, len(si)), replace=False); fi = rng.choice(fi, min(n, len(fi)), replace=False)
    X = np.vstack([F[si], F[fi]]); Y = np.r_[np.ones(len(si)), np.zeros(len(fi))]
    return RandomForestClassifier(80, max_depth=16, min_samples_leaf=3, n_jobs=-1, random_state=0).fit(X, Y)
p = train(skyS, fgS).predict_proba(F)[:, 1].reshape(R, W)
# second pass: learn from the confident parts of the whole picture, not just the boxes
k = np.ones((5, 5), np.uint8)
sm = cv2.erode((p > 0.93).astype(np.uint8), k, iterations=2).astype(bool) | skyS
fm = cv2.erode((p < 0.07).astype(np.uint8), k, iterations=2).astype(bool) | fgS
p = train(sm, fm).predict_proba(F)[:, 1].reshape(R, W).astype(np.float32)
lum = cv2.cvtColor(O, cv2.COLOR_BGR2GRAY).astype(np.float32)
for cx, cy, r, kind in C['discs']:
    d = (xx[:R] - cx) ** 2 + (yy[:R] - cy) ** 2 <= (r * 1.05) ** 2
    p[d & (lum[:R] > (100 if kind == 'moon' else 120))] = 1
for x0, y0, x1, y1 in C.get('force_fg', []): p[y0:y1, x0:x1] = 0
for poly in C.get('poly_fg', []):
    pm = np.zeros((R, W), np.uint8); cv2.fillPoly(pm, [np.array(poly, np.int32)], 1); p[pm > 0] = 0
p = cv2.medianBlur((p * 255).astype(np.uint8), 3).astype(np.float32) / 255
if C.get('roi'):
    # Hand-traced sky region, then colour rules inside it (used where towers match the sky's colour)
    roi = np.zeros((R, W), np.uint8)
    for poly in C['roi']: cv2.fillPoly(roi, [np.array(poly, np.int32)], 1)
    if C.get('bottom'):
        # Melissa's outline: the sky reaches down to her line in every column
        bot = skyline_bottom(C)
        top = np.zeros((R, W), np.uint8)
        cv2.fillPoly(top, [np.array(C['roof'], np.int32)], 1)
        left = np.full((R, W), 0)
        for ymax, lx in sorted(C.get('left', [(480, 305), (R, 245)]), reverse=True):
            left[:ymax] = lx
        roi = ((yy[:R] < bot[None, :]) & (top == 0) & (xx[:R] >= left)).astype(np.uint8)
    Ob = O[:R].astype(np.int32); bb, gg, rr_ = Ob[..., 0], Ob[..., 1], Ob[..., 2]
    lumn = 0.3 * rr_ + 0.59 * gg + 0.11 * bb
    pink = (rr_ > 140) & (rr_ - gg > 60)
    bright = lumn > 125
    cable = ((yy[:R] < 150) & (rr_ > bb + 8))
    cable |= (yy[:R] < 300) & (rr_ > bb - 5) & (lumn < 70)
    cable = cv2.dilate(cable.astype(np.uint8), np.ones((2, 2), np.uint8)) > 0
    moon = np.zeros((R, W), bool)
    for cx, cy, r in C.get('keep_discs', []): moon |= (xx[:R] - cx) ** 2 + (yy[:R] - cy) ** 2 <= r ** 2
    keep = np.zeros((R, W), np.uint8)
    for cx, cy, ax, ay in C.get('ellipses_fg', []): cv2.ellipse(keep, (cx, cy), (ax, ay), 0, 0, 360, 1, -1)
    keep = (keep > 0) & ((lumn > 75) | (rr_ > bb * 0.55))   # only the object itself, not the sky inside its ellipse
    keep = cv2.dilate(keep.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0
    rule = (roi > 0) & ~pink & ~bright & ~cable & ~moon & ~keep
    rule = cv2.morphologyEx(rule.astype(np.uint8), cv2.MORPH_OPEN, np.ones((2, 2), np.uint8))
    # stars and little lights inside the sky are still sky
    nf, lf, sf, _ = cv2.connectedComponentsWithStats((1 - rule) * roi, 8)
    for i in range(1, nf):
        if sf[i, cv2.CC_STAT_AREA] < 40: rule[lf == i] = 1
    p = rule.astype(np.float32)
if not C.get('roi'):
    # GrabCut: colour models plus a smoothness term, so the sky comes out as whole regions
    gc = np.where(p > 0.5, cv2.GC_PR_FGD, cv2.GC_PR_BGD).astype(np.uint8)
    gc[p > 0.97] = cv2.GC_FGD; gc[p < 0.03] = cv2.GC_BGD
    gc[skyS & (gc != cv2.GC_FGD)] = cv2.GC_PR_FGD; gc[fgS & (gc != cv2.GC_BGD)] = cv2.GC_PR_BGD
    gc[R - 12:] = cv2.GC_BGD
    for x0, y0, x1, y1 in C.get('pr_fg', []):
        sub = gc[y0:y1, x0:x1]; sub[sub == cv2.GC_FGD] = cv2.GC_PR_FGD
    for poly in C.get('poly_fg', []):
        pm = np.zeros((R, W), np.uint8); cv2.fillPoly(pm, [np.array(poly, np.int32)], 1); gc[pm > 0] = cv2.GC_BGD
    for poly in C.get('poly_sky', []):
        pm = np.zeros((R, W), np.uint8); cv2.fillPoly(pm, [np.array(poly, np.int32)], 1); gc[pm > 0] = cv2.GC_FGD
    bgd = np.zeros((1, 65), np.float64); fgd = np.zeros((1, 65), np.float64)
    cv2.grabCut(np.ascontiguousarray(O[:R]), gc, None, bgd, fgd, 4, cv2.GC_INIT_WITH_MASK)
    p = np.where((gc == cv2.GC_FGD) | (gc == cv2.GC_PR_FGD), 1.0, 0.0).astype(np.float32)
b = (p > 0.5).astype(np.uint8); b[R - 12:] = 0
n, lbl, st, _ = cv2.connectedComponentsWithStats(b, 8)
main = np.argmax(st[1:, cv2.CC_STAT_AREA]) + 1 if n > 1 else 0
keep = np.zeros_like(b)
for i in range(1, n):
    # big sky, or small gaps (between leaves, fronds) that the classifier is sure of
    if st[i, cv2.CC_STAT_AREA] >= (60 if C.get('roi') else 2500) or (st[i, cv2.CC_STAT_AREA] >= 25 and p[lbl == i].mean() > 0.85):
        keep[lbl == i] = 1
b = keep
nf, lf, sf, _ = cv2.connectedComponentsWithStats(1 - b, 8)
for i in range(1, nf):
    if sf[i, cv2.CC_STAT_AREA] < 120: b[lf == i] = 1   # specks inside the sky
tri = np.full(b.shape, 0.5)
k3 = np.ones((3, 3), np.uint8)
tri[cv2.erode(b, k3, iterations=2) > 0] = 1
tri[cv2.erode(1 - b, k3, iterations=2) > 0] = 0
a = np.clip(estimate_alpha_cf(O[:R, :, ::-1].astype(np.float64) / 255, tri), 0, 1)
a[a < 0.04] = 0; a[a > 0.96] = 1
if C.get('bottom'):
    bot = skyline_bottom(C)
    a = a * np.clip((bot[None, :] - yy[:R]) / C.get('feather', 10.0), 0, 1)
elif C.get('roi'):
    # the city haze melts into the sky instead of ending on a hard line
    ramp = np.clip((378 - yy[:R]) / 40.0, 0, 1) * np.clip((xx[:R] - 300) / 25.0, 0, 1)
    ramp = np.where((xx[:R] > 640) | (yy[:R] < 300), np.clip((xx[:R] - 300) / 25.0, 0, 1), ramp)
    a = a * ramp
a[R - 12:] = 0
full = np.zeros((H, W), np.float32); full[:R] = a
np.save(f'/tmp/ns/{name}_alpha.npy', full)
v = (O[:R] * (1 - a[..., None]) + np.array([60, 255, 60]) * a[..., None]).astype(np.uint8)
cv2.imwrite(f'/tmp/ns/edge_{name}.png', cv2.resize(v, None, fx=0.75, fy=0.75, interpolation=cv2.INTER_AREA))
