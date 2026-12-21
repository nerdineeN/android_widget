import sys, cv2, numpy as np
sys.path.insert(0, '/tmp/ns')
from cfg import CFG
from sklearn.ensemble import RandomForestClassifier
from pymatting import estimate_alpha_cf
name = sys.argv[1]; C = CFG[name]
O = cv2.imread(f'/tmp/new/{name}.png'); H, W = O.shape[:2]; R = C['R']
lab = cv2.cvtColor(O, cv2.COLOR_BGR2LAB).astype(np.float32)
yy, xx = np.mgrid[0:H, 0:W]
blur = cv2.GaussianBlur(lab, (0, 0), 2)
feat = np.dstack([lab, blur, yy[..., None] * C.get('yw', 1/30.0)])
X=[];Y=[]
for lst,l in ((C['sky'],1),(C['fg'],0)):
    for x0,y0,x1,y1 in lst:
        f = feat[y0:y1:2, x0:x1:2].reshape(-1, feat.shape[2]); X.append(f); Y.append(np.full(len(f), l))
clf = RandomForestClassifier(60, max_depth=10, n_jobs=-1, random_state=0).fit(np.vstack(X), np.concatenate(Y))
p = clf.predict_proba(feat[:R].reshape(-1, feat.shape[2]))[:, 1].reshape(R, W).astype(np.float32)
lum = cv2.cvtColor(O, cv2.COLOR_BGR2GRAY).astype(np.float32)
# painted moon/sun: bright disc pixels are sky; dark spires crossing them stay land
for cx, cy, r, kind in C['discs']:
    d = (xx[:R]-cx)**2 + (yy[:R]-cy)**2 <= (r*1.05)**2
    bright = lum[:R] > (100 if kind == 'moon' else 120)
    p[d & bright] = 1
p = cv2.GaussianBlur(p, (0,0), 1.2)
b = (p > 0.5).astype(np.uint8); b[R-10:] = 0
def keep_big(m, minA):
    n, l, st, _ = cv2.connectedComponentsWithStats(m, 8)
    out = np.zeros_like(m)
    for i in range(1, n):
        if st[i, cv2.CC_STAT_AREA] >= minA: out[l == i] = 1
    return out
b = keep_big(b, 3000)
b = 1 - keep_big(1 - b, 250)
tri = np.full(b.shape, 0.5); k = np.ones((3,3), np.uint8)
tri[cv2.erode(b, k, iterations=2) > 0] = 1
tri[cv2.erode(1-b, k, iterations=2) > 0] = 0
a = np.clip(estimate_alpha_cf(O[:R, :, ::-1].astype(np.float64)/255, tri), 0, 1)
a[R-10:] = 0
full = np.zeros((H, W), np.float32); full[:R] = a
np.save(f'/tmp/ns/{name}_alpha.npy', full)
v = O[:R].astype(np.float32); m = a[..., None]
v = v*(1-m) + np.array([255,0,255])*m
cv2.imwrite(f'/tmp/ns/{name}_view.png', cv2.resize(v.astype(np.uint8), None, fx=0.5, fy=0.5))
