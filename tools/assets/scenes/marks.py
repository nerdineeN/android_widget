# Melissa's marks on her sunset screenshots (painting pixels): the hazy distant towers in those
# columns become clean sky down to the bottom of her strokes, fading out over the last few rows.
import cv2, numpy as np
name = 'neon'
O = cv2.imread(f'/tmp/new/{name}.png'); H, W = O.shape[:2]
a = np.load(f'/tmp/ns/{name}_alpha.npy')
mk = np.load('/tmp/ns/neon_marks.npy') | np.load('/tmp/ns/neon_marks2.npy')
yy, xx = np.mgrid[0:H, 0:W]
mk = cv2.dilate(mk.astype(np.uint8), np.ones((5, 13), np.uint8)) > 0
mk[600:] = False
mk[380:528, 388:437] = True    # the hazy spire she marked twice goes completely
bottom = np.full(W, -1.0)
for x in range(W):
    ys = np.nonzero(mk[:, x])[0]
    if len(ys): bottom[x] = ys.max() + 6
# smooth the bottom line so it doesn't follow every wobble of a finger stroke
valid = bottom > 0
bs = np.where(valid, bottom, 0); bs = np.convolve(bs, np.ones(9) / 9, 'same'); vs = np.convolve(valid.astype(float), np.ones(9) / 9, 'same')
bottom = np.where(valid, bs / np.maximum(vs, 1e-3), -1)
region = (yy < bottom[None, :]).astype(np.float32) * np.clip((bottom[None, :] - yy) / 18.0, 0, 1)
colw = cv2.GaussianBlur(valid.astype(np.float32)[None, :].repeat(3, 0), (0, 0), 3)[1]
region *= colw[None, :]
region *= np.clip((yy - 360) / 15.0, 0, 1)   # only the skyline band, never the blossoms above
keep = np.zeros((H, W), np.uint8)
cv2.fillPoly(keep, [np.array([(322, 380), (346, 370), (380, 395), (386, 640), (316, 640), (316, 440)], np.int32)], 1)  # the big lit tower
keep[:, :211] = 1; keep[:, 226:252] = 1          # dragon-sign pillar, lantern chain
cv2.fillPoly(keep, [np.array([(170, 170), (302, 170), (302, 420), (282, 446), (258, 470), (226, 470), (170, 440)], np.int32)], 1)  # lantern
for cx, cy, ax, ay in [(555, 449, 31, 15), (485, 508, 37, 19), (485, 555, 12, 40), (556, 478, 8, 18)]:
    cv2.ellipse(keep, (cx, cy), (ax, ay), 0, 0, 360, 1, -1)
keepf = cv2.GaussianBlur(keep.astype(np.float32), (0, 0), 1.0)
region *= (1 - keepf)
a = np.maximum(a, region)
np.save(f'/tmp/ns/{name}_alpha.npy', a)
