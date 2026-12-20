import cv2, numpy as np
a = np.load('/tmp/porch/alpha_sky.npy')[:700]
H, W = a.shape
yy, xx = np.mgrid[0:H, 0:W]
far = np.zeros_like(a)
# the mountains and hills seen through the porch opening
far[(yy > 380) & (xx > 236)] = 1
# the hanging lantern and its hook stay in front: there only the sky counts
box = (slice(300, 575), slice(236, 390))
far[box] = 0
far = np.maximum(far, a)
far = cv2.GaussianBlur(far, (0, 0), 0.8)
far = np.maximum(far, a)
# fence post top and the town roofs at the bottom: fade the band out
fade = np.clip((690 - yy) / 60, 0, 1)
far = np.maximum(far * fade, a)
img = np.dstack([np.full_like(far, 255)] * 3 + [far * 255]).astype(np.uint8)
cv2.imwrite('/home/user/android_widget/app/src/main/assets/porch_far.png', img)
O = cv2.imread('/tmp/porch/art.png')[:700].astype(np.float32)
v = O * (1 - far[..., None] * 0.6) + np.array([255, 0, 255]) * far[..., None] * 0.6
cv2.imwrite('/tmp/porch/farview.png', v.astype(np.uint8)[:, 150:])
