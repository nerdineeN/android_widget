import cv2, numpy as np
from sklearn.ensemble import RandomForestClassifier
from pymatting import estimate_alpha_cf, estimate_foreground_ml
O = cv2.imread('/tmp/porch/art.png'); H, W = O.shape[:2]
lab = cv2.cvtColor(O, cv2.COLOR_BGR2LAB).astype(np.float32)
yy, xx = np.mgrid[0:H, 0:W]
blur = cv2.GaussianBlur(lab, (0, 0), 2)
feat = np.dstack([lab, blur, yy[..., None] / 30.0])
sky = [(480,200,620,250),(650,120,760,170),(600,180,930,380),(380,280,600,400),(330,330,450,380),(400,400,560,500),(570,380,740,430),(860,380,941,430),(380,500,460,540),(800,90,860,110)]
fg = [(320,90,520,140),(560,40,760,95),(820,60,941,100),(190,300,225,700),(270,420,340,520),(250,385,360,410),(620,470,900,560),(430,570,560,640),(240,600,400,650),(700,520,941,640),(200,150,420,220),(240,230,285,310),(470,135,540,160),(600,60,700,95)]
X=[];Y=[]
for lst,lab_ in ((sky,1),(fg,0)):
    for x0,y0,x1,y1 in lst:
        f = feat[y0:y1:2, x0:x1:2].reshape(-1, feat.shape[2]); X.append(f); Y.append(np.full(len(f), lab_))
X=np.vstack(X);Y=np.concatenate(Y)
clf = RandomForestClassifier(60, max_depth=10, n_jobs=-1, random_state=0).fit(X, Y)
R = 700
p = clf.predict_proba(feat[:R].reshape(-1, feat.shape[2]))[:, 1].reshape(R, W)
p[:, :175] = 0  # left post and porch
p = cv2.GaussianBlur(p.astype(np.float32), (0,0), 1.2)
np.save('/tmp/porch/p.npy', p)
cv2.imwrite('/tmp/porch/p.png', (p*255).astype(np.uint8))
# ---- clean up and matte the edge ----
b = (p > 0.5).astype(np.uint8)
b[650:] = 0
ridge = np.array([(560,510),(610,505),(625,480),(650,460),(675,447),(705,455),(735,430),(750,412),(770,407),(790,420),(820,435),(860,440),(890,455),(910,442),(930,440),(941,445),(941,700),(560,700)], np.int32)
ridge[:, 1] += 2
cv2.fillPoly(b, [ridge], 0)
b[520:545, 380:420] = 1
b[520:538, 430:470] = 1
reg = O[505:570, 380:520].astype(int)
orange = ((reg[..., 2] - reg[..., 0]) > 70) & (reg.sum(2) > 420)
b[505:570, 380:520][orange] = 1
def keep_big(m, minA):
    n, l, st, _ = cv2.connectedComponentsWithStats(m, 8)
    out = np.zeros_like(m)
    for i in range(1, n):
        if st[i, cv2.CC_STAT_AREA] >= minA: out[l == i] = 1
    return out
b = keep_big(b, 4000)
b = 1 - keep_big(1 - b, 300)   # fill small dark specks inside the sky (cloud shadows)
tri = np.full(b.shape, 0.5, np.float64)
k = np.ones((3, 3), np.uint8)
tri[cv2.erode(b, k, iterations=2) > 0] = 1
tri[cv2.erode(1 - b, k, iterations=2) > 0] = 0
img = O[:R, :, ::-1].astype(np.float64) / 255
a = estimate_alpha_cf(img, tri)
a = np.clip(a, 0, 1)
a[650:] = 0
a[:, :175] = 0
full = np.zeros((H, W), np.float32); full[:R] = a
np.save('/tmp/porch/alpha_sky.npy', full)
cv2.imwrite('/tmp/porch/sky.png', (full[:R] * 255).astype(np.uint8))
