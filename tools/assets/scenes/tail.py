"""Cut the cat's curled tail tip out of each neon keyframe so the app can swish it.

Writes neon_tail.png (the four time-of-day versions side by side, night/morning/midday/sunset)
and patches the hole in each keyframe so the tail can move away from where it was painted.
Run after relight.py and before export.py.
"""
import cv2, numpy as np
POLY = [(266, 904), (273, 900), (283, 900), (290, 906), (295, 913), (301, 918), (307, 920), (311, 923),
        (312, 932), (301, 932), (290, 931), (282, 929), (275, 926), (268, 919)]
O = cv2.imread('/tmp/new/neon.png')
x0, y0, x1, y1 = 262, 896, 316, 936   # sprite box in painting pixels
poly = np.zeros(O.shape[:2], np.uint8); cv2.fillPoly(poly, [np.array(POLY, np.int32)], 255)
soft = cv2.GaussianBlur(poly.astype(np.float32) / 255, (0, 0), 0.8)
b, g, r = [O[..., i].astype(np.float32) for i in range(3)]
lum = 0.3 * r + 0.59 * g + 0.11 * b
# the tail is dark fur with a warm rim light; the city behind it is light blue and pink
a = np.maximum(np.clip((135 - lum) / 70, 0, 1), np.clip((r - b - 40) / 40, 0, 1)) * soft
a[:, 303:] = np.maximum(a[:, 303:], soft[:, 303:])   # the root joins the body: keep it solid
a = cv2.GaussianBlur(a, (0, 0), 0.6)
hole = cv2.dilate((a > 0.05).astype(np.uint8), np.ones((5, 5), np.uint8))
hole[:, 305:] = 0      # the body behind the root stays as painted (always covered)
hole[929:, :] = 0      # never repaint the railing
sprites = []
for n in ['night', 'morning', 'midday', 'sunset']:
    p = f'/tmp/ns/neon_{n}.png'
    K = cv2.imread(p)
    spr = np.dstack([K[y0:y1, x0:x1], (a[y0:y1, x0:x1] * 255).astype(np.uint8)])
    sprites.append(spr)
    K2 = cv2.inpaint(K, hole, 5, cv2.INPAINT_TELEA)
    cv2.imwrite(p, K2)
cv2.imwrite('/home/user/android_widget/app/src/main/assets/neon_tail.png', np.hstack(sprites))
print('tail sprite box', x0, y0, x1 - x0, y1 - y0)
