import cv2, numpy as np
O = cv2.imread('/tmp/work/art.png')  # original night, 941x1672
H, W = O.shape[:2]
a_land = np.load('/tmp/kf2/alpha.npy'); Fd = np.load('/tmp/kf2/F.npy')
skyO = 1 - a_land
Od = O.astype(np.float32).copy(); Od[:790] = Fd * a_land[..., None] + O[:790] * (1 - a_land[..., None])
# where it is pure sky keep the original; edge pixels take the cleaned castle colour
Od[:790] = np.where((a_land > 0.02)[..., None], Fd, O[:790])
O = np.clip(Od, 0, 255).astype(np.uint8)
Ometa = O.copy()
cv2.imwrite('/tmp/kf2/orig_sky.png', (skyO * 255).astype(np.uint8))

def lab_stats(img, m):
    lab = cv2.cvtColor(img, cv2.COLOR_BGR2LAB).astype(np.float32)
    sel = lab[m > 0.5]
    return lab, sel.mean(0), sel.std(0) + 1e-3

def transfer(src, msrc, ref, mref, amount=1.0):
    lab, ms, ss = lab_stats(src, msrc)
    _, mr, sr = lab_stats(ref, mref)
    out = (lab - ms) / ss * sr + mr
    out = lab + (out - lab) * amount
    return cv2.cvtColor(np.clip(out, 0, 255).astype(np.uint8), cv2.COLOR_LAB2BGR)

def painting_sky(name):
    P = cv2.imread(f'/tmp/kf/{name}.png'); ph, pw = P.shape[:2]
    m = cv2.imread(f'/tmp/kf/{name}_sky2.png', 0)
    full = np.zeros((ph, pw), np.uint8); full[:m.shape[0]] = m
    rows = m.shape[0]
    # fill everything that is not sky (castle, leaves, arch) by inpainting
    hole = ((full[:rows] < 128).astype(np.uint8) * 255)
    hole = cv2.dilate(hole, np.ones((5, 5), np.uint8), iterations=2)
    # Fill holes (their castle, leaves) by mirroring the real sky beside them, row by row,
    # so the fill keeps the sky's own texture instead of a blurry smear.
    src = P[:rows].astype(np.float32); filled = src.copy()
    for yv in range(rows):
        hrow = hole[yv] > 0
        if not hrow.any(): continue
        xs = np.where(~hrow)[0]
        if len(xs) == 0:
            filled[yv] = filled[yv - 1] if yv else src[yv]; continue
        for xv in np.where(hrow)[0]:
            j = np.searchsorted(xs, xv)
            left = xs[j - 1] if j > 0 else None
            right = xs[j] if j < len(xs) else None
            if left is not None and (right is None or xv - left <= right - xv):
                sx = left - (xv - left)
                sx = sx if sx >= 0 and not hrow[sx] else left
            else:
                sx = right + (right - xv)
                sx = sx if sx < pw and not hrow[sx] else right
            filled[yv, xv] = src[yv, sx]
    filled = filled.astype(np.uint8)
    soft = cv2.GaussianBlur(filled, (0, 0), 2.5)
    hm = cv2.GaussianBlur(hole.astype(np.float32) / 255, (0, 0), 3)[..., None]
    filled = (filled * (1 - hm * 0.6) + soft * hm * 0.6).astype(np.uint8)
    clean = np.where(hole[..., None] > 0, filled, P[:rows])
    # crop the right-hand part (sky away from the arch) and fit it to the original sky box
    x0 = int(pw * 0.42)
    crop = clean[:, x0:]
    out = cv2.resize(crop, (W - 100, 790), interpolation=cv2.INTER_CUBIC)
    # remove small dark specks (bits of leaves and spires left in the borrowed sky)
    med = cv2.medianBlur(out, 21)
    dark = (med.astype(int).sum(2) - out.astype(int).sum(2)) > 45
    dark = cv2.dilate(dark.astype(np.uint8), np.ones((3, 3), np.uint8), iterations=2) > 0
    out[dark] = med[dark]
    return out, P, full

land = (1 - skyO)
landM = np.zeros((H, W), np.float32); landM[:skyO.shape[0]] = 1 - skyO; landM[skyO.shape[0]:] = 1
for name, amount in [('morning', 0.8), ('midday', 0.85), ('sunset', 0.75)]:
    sky, P, pmask = painting_sky(name)
    ph = P.shape[0]
    pland = np.ones(P.shape[:2], np.float32); pland[pmask > 128] = 0
    pland[: int(ph * 0.3)] *= 0  # ignore top band (leaves) when measuring the land colours
    relit = transfer(O, landM * (np.arange(H)[:, None] > 250), P, pland, amount)
    lift = {'morning': (1.06, 6), 'midday': (1.14, 12), 'sunset': (1.0, 0)}[name]
    lab = cv2.cvtColor(relit, cv2.COLOR_BGR2LAB).astype(np.float32)
    lab[..., 0] = np.clip(lab[..., 0] * lift[0] + lift[1], 0, 255)
    relit = cv2.cvtColor(lab.astype(np.uint8), cv2.COLOR_LAB2BGR)
    out = relit.astype(np.float32)
    big = np.zeros_like(out); big[:790, 100:] = sky
    big[:790, :100] = sky[:, :1]
    a = np.zeros((H, W, 1), np.float32); a[:skyO.shape[0], :, 0] = skyO
    out = out * (1 - a) + big * a
    # Distant mountains by the lamp: atmospheric haze in this sky's own colour, so the
    # horizon melts into the sky instead of showing a band of re-coloured night mountains.
    yy2, xx2 = np.mgrid[0:H, 0:W]
    skyrow = big[675:690, 200:540].reshape(-1, 3).mean(0)
    lumO = cv2.cvtColor(Ometa, cv2.COLOR_BGR2GRAY).astype(np.float32)
    rel = lumO / (cv2.GaussianBlur(lumO, (0, 0), 25) + 1)
    hz = np.clip((860 - yy2) / 130, 0, 1) * np.clip((yy2 - 660) / 25, 0, 1)
    hz *= np.clip((560 - xx2) / 30, 0, 1) * np.clip((xx2 - 200) / 40, 0, 1)
    ob = Ometa.astype(int)
    warm = ((ob[..., 2] > ob[..., 0] + 60) & (ob.sum(2) > 330)).astype(np.uint8)   # lamp, gold leaves: leave alone
    warm = cv2.dilate(warm, np.ones((3, 3), np.uint8), iterations=2) > 0
    hz[warm] = 0
    hz *= 0.55 + 0.45 * np.clip((lumO - 25) / 45, 0, 1)
    hz = cv2.GaussianBlur(hz, (0, 0), 3) * np.clip(1 - (yy2 - 730) / 260, 0.5, 1.0)
    haze = skyrow[None, None, :] * (0.82 + 0.25 * (rel[..., None] - 1)) 
    out = out * (1 - hz[..., None]) + np.clip(haze, 0, 255) * hz[..., None]
    cv2.imwrite(f'/tmp/kf2/orig_{name}.png', out.astype(np.uint8))

#row = [cv2.resize(cv2.imread(f'/tmp/kf/orig_{n}.png'), (330, 586)) for n in ['night', 'morning', 'midday', 'sunset']]
#cv2.imwrite('/tmp/work/orig_all.png', np.hstack(row))
