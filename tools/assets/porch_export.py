import cv2, numpy as np
A = '/home/user/android_widget/app/src/main/assets/'
O = cv2.imread('/tmp/porch/art.png'); H, W = O.shape[:2]
for n in ['night', 'morning', 'midday', 'sunset']:
    cv2.imwrite(A + f'porch_kf_{n}.jpg', cv2.imread(f'/tmp/porch/porch_{n}.png'), [cv2.IMWRITE_JPEG_QUALITY, 92])
a = np.load('/tmp/porch/alpha_sky.npy')[:700]
sky = np.dstack([np.full_like(a, 255)] * 3 + [a * 255]).astype(np.uint8)
cv2.imwrite(A + 'porch_sky.png', sky)
b, g, r = [O[..., i].astype(np.float32) for i in range(3)]
lum = 0.3 * r + 0.59 * g + 0.11 * b
glow = np.clip((lum - 175) / 50, 0, 1) * np.clip((r - b - 40) / 50, 0, 1)
glow = np.maximum(glow, np.clip((lum - 215) / 30, 0, 1))
full = np.zeros((H, W), np.float32); full[:700] = a
glow *= (1 - full)
keepm = np.zeros_like(glow)
for x0_, y0_, x1_, y1_ in [(0, 380, 140, 920), (240, 350, 380, 570), (700, 1020, 860, 1195), (380, 600, 941, 820)]:
    keepm[y0_:y1_, x0_:x1_] = 1
glow *= keepm
glow = cv2.GaussianBlur(glow, (0, 0), 1.2)
ys, xs = np.where(glow > 0.03)
y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
print('lights bbox', x0, y0, x1, y1)
L = np.dstack([O[y0:y1, x0:x1] * (glow[y0:y1, x0:x1, None] > 0.004), (glow[y0:y1, x0:x1] * 255).astype(np.uint8)])
cv2.imwrite(A + 'porch_lights.png', L)
