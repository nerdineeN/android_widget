"""Neon sign layers for the app's moving neon (chases, flicker, hologram glitch).

Each region of cfg 'fx' (x0, y0, x1, y1, mode) becomes <name>_fx<i>.png: the sign's own
bright tubes, cut out with soft alpha, so the app can brighten, dim or chase light along them.
"""
import sys, cv2, numpy as np
sys.path.insert(0, '/tmp/ns')
from cfg import CFG
name = sys.argv[1]; C = CFG[name]
A = '/home/user/android_widget/app/src/main/assets/'
O = cv2.imread(f'/tmp/new/{name}.png'); b, g, r = [O[..., i].astype(np.float32) for i in range(3)]
lum = 0.3 * r + 0.59 * g + 0.11 * b
pink = np.clip((lum - 110) / 60, 0, 1) * np.clip((r - g - 25) / 40, 0, 1) * np.clip((b - g) / 20, 0, 1)
pink = np.maximum(pink, np.clip((lum - 185) / 40, 0, 1) * np.clip((b - g + 10) / 20, 0, 1))   # the white-hot tube cores
bright = np.clip((lum - 120) / 60, 0, 1)
for i, (x0, y0, x1, y1, mode) in enumerate(C['fx']):
    m = (bright if mode == 4 else pink)[y0:y1, x0:x1]
    m = cv2.GaussianBlur(m, (0, 0), 0.7)
    L = np.dstack([O[y0:y1, x0:x1], (m * 255).astype(np.uint8)])
    cv2.imwrite(A + f'{name}_fx{i}.png', L)
    print(i, mode, x1 - x0, y1 - y0, round(float(m.mean()), 3))
