import cv2, numpy as np
s = cv2.imread('/tmp/work/moon_sprite_v07.png', -1).astype(np.float32)
S = s.shape[0]; c = S / 2 - 0.5 + 0.5  # sprite centre (153)
Y, X = np.mgrid[0:S, 0:S]; d = np.hypot(X - 153, Y - 153)
RE = 138.5
col = s[..., :3]
# soften the stair-stepped painted rim, keep the inside sharp
soft = cv2.GaussianBlur(col, (0, 0), 1.3)
w = np.clip((d - 132) / 5, 0, 1)[..., None]
col = col * (1 - w) + soft * w
alpha = np.clip((RE - d) / 1.4 + 0.5, 0, 1)
out = np.dstack([col, alpha * 255]).clip(0, 255).astype(np.uint8)
out[alpha == 0, :3] = 0
cv2.imwrite('/home/user/android_widget/app/src/main/assets/moon_sprite.png', out)
bg = np.zeros((S, S, 3), np.float32); bg[:] = (60, 30, 20)
im = (out[..., :3] * alpha[..., None] + bg * (1 - alpha[..., None])).astype(np.uint8)
cv2.imwrite('/tmp/work/rim2.png', cv2.resize(im[200:306, 180:306], None, fx=5, fy=5, interpolation=cv2.INTER_NEAREST))
