import sys, cv2, numpy as np
sys.path.insert(0, '/tmp/ns')
from cfg import CFG
A = '/home/user/android_widget/app/src/main/assets/'
for name, C in CFG.items():
    R = C['R']
    for n in ['night', 'morning', 'midday', 'sunset']:
        cv2.imwrite(A + f'{name}_kf_{n}.jpg', cv2.imread(f'/tmp/ns/{name}_{n}.png'), [cv2.IMWRITE_JPEG_QUALITY, 92])
    a = np.load(f'/tmp/ns/{name}_alpha.npy')[:R]
    cv2.imwrite(A + f'{name}_sky.png', np.dstack([np.full_like(a, 255)] * 3 + [a * 255]).astype(np.uint8))
    O = cv2.imread(f'/tmp/new/{name}.png')
    w = np.load(f'/tmp/ns/{name}_warm.npy')
    b, g, r = [O[..., i].astype(np.float32) for i in range(3)]
    lum = 0.3 * r + 0.59 * g + 0.11 * b
    glow = w * np.clip((lum - 195) / 35, 0, 1) * np.clip((r - b - 70) / 40, 0, 1)
    if name == 'neon': glow = np.maximum(glow, w * np.clip((lum - 150) / 50, 0, 1))
    glow = cv2.GaussianBlur(glow, (0, 0), 1.0)
    yy, xx = np.mgrid[0:glow.shape[0], 0:glow.shape[1]]
    for cx, cy, rr in C.get('keep_discs', []):
        glow[(xx - cx) ** 2 + (yy - cy) ** 2 <= (rr * 1.2) ** 2] = 0
    print(name, 'glow coverage', round(float((glow > 0.2).mean()), 4))
    ys, xs = np.where(glow > 0.03)
    y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
    L = np.dstack([O[y0:y1, x0:x1] * (glow[y0:y1, x0:x1, None] > 0.004), (glow[y0:y1, x0:x1] * 255).astype(np.uint8)])
    cv2.imwrite(A + f'{name}_lights.png', L)
    print(name, 'lights at', x0, y0, 'size', x1 - x0, y1 - y0, 'skyRows', R)
