"""Cut a swishing tail out of a scene's keyframes so the app can move it.

python3 tail.py neon    (the cat on the railing; run after relight.py, before export.py)
python3 tail.py porch   (the horse; works on the porch keyframe jpgs, kept as originals in SRC)

Writes <prefix>tail.png (the four time-of-day versions side by side: night, morning, midday,
sunset) and paints the tail out of each keyframe so it can move away from where it was painted.
"""
import sys, cv2, numpy as np
ASSETS = '/home/user/android_widget/app/src/main/assets/'
TAILS = {
    'neon': dict(src='/tmp/new/neon.png', prefix='neon_', box=(262, 896, 316, 936), dark=135,
                 kf=lambda n: f'/tmp/ns/neon_{n}.png', kf_in=lambda n: f'/tmp/ns/neon_{n}.png',
                 poly=[(266, 904), (273, 900), (283, 900), (290, 906), (295, 913), (301, 918), (307, 920), (311, 923),
                       (312, 932), (301, 932), (290, 931), (282, 929), (275, 926), (268, 919)],
                 solid=lambda xx, yy: xx >= 303,                 # the root joins the body
                 keep=lambda xx, yy: (xx >= 305) | (yy >= 929)),  # body and railing stay as painted
    'porch': dict(src='/home/user/android_widget/images/western-porch-sunset.png', prefix='porch_', box=(546, 788, 592, 922), dark=125,
                  kf=lambda n: ASSETS + f'porch_kf_{n}.jpg', kf_in=lambda n: f'/tmp/porch_kf_orig/porch_kf_{n}.jpg',
                  poly=[(551, 795), (560, 792), (570, 796), (576, 806), (579, 822), (581, 842), (584, 860), (586, 880), (585, 900),
                        (580, 918), (568, 918), (565, 900), (563, 880), (560, 862), (560, 848), (565, 838), (566, 812), (560, 803)],
                  solid=lambda xx, yy: (yy < 806),
                  keep=lambda xx, yy: ((xx < 566) & (yy < 846)) | (xx < 562)),  # rump and hind leg stay
}
T = TAILS[sys.argv[1]]
O = cv2.imread(T['src'])
x0, y0, x1, y1 = T['box']
yy, xx = np.mgrid[0:O.shape[0], 0:O.shape[1]]
poly = np.zeros(O.shape[:2], np.uint8); cv2.fillPoly(poly, [np.array(T['poly'], np.int32)], 255)
soft = cv2.GaussianBlur(poly.astype(np.float32) / 255, (0, 0), 0.8)
b, g, r = [O[..., i].astype(np.float32) for i in range(3)]
lum = 0.3 * r + 0.59 * g + 0.11 * b
# dark fur and hair against a lighter background; neon cat also has a warm rim light
a = np.clip((T['dark'] - lum) / 70, 0, 1)
if sys.argv[1] == 'neon': a = np.maximum(a, np.clip((r - b - 40) / 40, 0, 1))
a *= soft
sm = T['solid'](xx, yy) & (soft > 0.5)
a[sm] = np.maximum(a[sm], soft[sm])
a = cv2.GaussianBlur(a, (0, 0), 0.6)
hole = cv2.dilate((a > 0.05).astype(np.uint8), np.ones((5, 5), np.uint8))
hole[T['keep'](xx, yy)] = 0
sprites = []
for n in ['night', 'morning', 'midday', 'sunset']:
    K = cv2.imread(T['kf_in'](n))
    sprites.append(np.dstack([K[y0:y1, x0:x1], (a[y0:y1, x0:x1] * 255).astype(np.uint8)]))
    K2 = cv2.inpaint(K, hole, 5, cv2.INPAINT_TELEA)
    out = T['kf'](n)
    cv2.imwrite(out, K2, [cv2.IMWRITE_JPEG_QUALITY, 92] if out.endswith('.jpg') else [])
cv2.imwrite(ASSETS + f"{T['prefix']}tail.png", np.hstack(sprites))
print('tail sprite box', x0, y0, x1 - x0, y1 - y0)
