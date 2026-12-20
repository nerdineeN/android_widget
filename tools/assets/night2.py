import cv2, numpy as np
N = cv2.imread('/tmp/kf/orig_night_nomoon.png')        # moon already painted out of the sky
a = np.load('/tmp/kf2/alpha.npy'); Fd = np.load('/tmp/kf2/F.npy')
H, W = N.shape[:2]
top = N[:790].copy()
# rebuild the sky right up to the castle edge from the open sky around it
oldsky = cv2.imread('/tmp/kf/orig_sky.png', 0).astype(np.float32) / 255
yy, xx = np.mgrid[0:790, 0:W]; dm = np.hypot(xx - 657, yy - 304)
stale = (oldsky < 0.97) & (dm < 149 * 1.85)       # bits of the painted moon the old cut left behind
hole = cv2.dilate(((a > 0.02) | stale).astype(np.uint8) * 255, np.ones((3, 3), np.uint8), iterations=3)
bg = cv2.inpaint(top, hole, 6, cv2.INPAINT_TELEA).astype(np.float32)
out = N.astype(np.float32)
out[:790] = Fd * a[..., None] + bg * (1 - a[..., None])
# Near the horizon by the lamp the original painting is already right: keep it as it is.
keep = np.clip((yy - 670) / 25.0, 0, 1) * np.clip((560 - xx) / 30.0, 0, 1)
out[:790] = out[:790] * (1 - keep[..., None]) + N[:790].astype(np.float32) * keep[..., None]
cv2.imwrite('/tmp/kf2/orig_night.png', np.clip(out, 0, 255).astype(np.uint8))
