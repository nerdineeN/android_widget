from PIL import Image, ImageDraw, ImageFilter
import math, random, os
S = 2048; OUT = 512
GOLD = (236, 199, 110, 255)
def bg():
    im = Image.new('RGBA', (S, S))
    d = ImageDraw.Draw(im)
    for r in range(S // 2, 0, -4):          # violet radial
        t = r / (S / 2)
        c = tuple(int(a + (b - a) * t) for a, b in zip((62, 48, 120), (22, 17, 52)))
        d.ellipse([S/2 - r*1.45, S*0.38 - r*1.45, S/2 + r*1.45, S*0.38 + r*1.45], fill=c + (255,))
    rnd = random.Random(7)
    for _ in range(26):                     # faint stars
        x, y, s = rnd.uniform(0, S), rnd.uniform(0, S), rnd.uniform(5, 12)
        a = rnd.randint(60, 150)
        d.ellipse([x - s, y - s, x + s, y + s], fill=(255, 236, 190, a))
    # thin gold inner rim
    d.rounded_rectangle([60, 60, S - 60, S - 60], radius=430, outline=(236, 199, 110, 70), width=10)
    return im
W = 92  # stroke
def round_mask(m, r=30):
    return m.filter(ImageFilter.GaussianBlur(r)).point(lambda v: 255 if v > 128 else 0).filter(ImageFilter.GaussianBlur(2))
def from_mask(m):
    g = Image.new('RGBA', (S, S)); g.paste(Image.new('RGBA', (S, S), GOLD), (0, 0), m); return g
def outline_of(m, w=W):
    inner = m.filter(ImageFilter.MinFilter(9))
    for _ in range(int(w / 8) - 1): inner = inner.filter(ImageFilter.MinFilter(9))
    from PIL import ImageChops
    return ImageChops.subtract(m, inner)

def finish(glyph, name):
    base = bg()
    glow = glyph.filter(ImageFilter.GaussianBlur(40))
    glow2 = Image.new('RGBA', (S, S), (255, 210, 120, 0)); glow2.putalpha(glow.getchannel('A').point(lambda v: int(v * 0.8)))
    base.alpha_composite(glow2); base.alpha_composite(glyph)
    base.resize((OUT, OUT), Image.LANCZOS).save(f'/tmp/icons/{name}.png')
def new():
    g = Image.new('RGBA', (S, S)); return g, ImageDraw.Draw(g)
def arc(d, box, a0, a1, w=W): d.arc(box, a0, a1, fill=GOLD, width=w)
def line(d, pts, w=W):
    d.line(pts, fill=GOLD, width=w, joint='curve')
    for p in (pts[0], pts[-1]): d.ellipse([p[0]-w/2, p[1]-w/2, p[0]+w/2, p[1]+w/2], fill=GOLD)
def star(d, x, y, r, w=None):
    pts = []
    for i in range(8):
        a = math.pi / 4 * i; rr = r if i % 2 == 0 else r * 0.28
        pts.append((x + rr * math.cos(a - math.pi/2), y + rr * math.sin(a - math.pi/2)))
    d.polygon(pts, fill=GOLD)
def crescent(g, cx, cy, r, off=0.38):
    m = Image.new('L', (S, S)); md = ImageDraw.Draw(m)
    md.ellipse([cx-r, cy-r, cx+r, cy+r], fill=255)
    md.ellipse([cx-r+r*off*2.0, cy-r-r*off*0.6, cx+r+r*off*2.0, cy+r-r*off*0.6], fill=0)
    g.paste(Image.new('RGBA', (S, S), GOLD), (0, 0), m)

# Phone: handset (a curved grip with an ear and a mouth piece)
m = Image.new('L', (S, S)); md = ImageDraw.Draw(m)
ccx, ccy, R = 1500, 560, 880
md.arc([ccx-R, ccy-R, ccx+R, ccy+R], 100, 170, fill=255, width=210)
for ang in (100, 170):
    a = math.radians(ang); ux, uy = math.cos(a), math.sin(a); vx, vy = -uy, ux
    r0, r1, hw = R - 330, R + 20, 170
    pts = [(ccx + ux*r0 + vx*hw, ccy + uy*r0 + vy*hw), (ccx + ux*r1 + vx*hw, ccy + uy*r1 + vy*hw),
           (ccx + ux*r1 - vx*hw, ccy + uy*r1 - vy*hw), (ccx + ux*r0 - vx*hw, ccy + uy*r0 - vy*hw)]
    md.polygon(pts, fill=255)
g = from_mask(round_mask(m, 40)); d = ImageDraw.Draw(g)
star(d, 1400, 720, 170)
finish(g, 'phone')
# Maps: pin (teardrop outline)
m = Image.new('L', (S, S)); md = ImageDraw.Draw(m)
cx, cy, r = 1024, 860, 440
ph = math.asin(r / (1660 - cy)); tx, ty = r * math.cos(ph), r * math.sin(ph)
md.ellipse([cx-r, cy-r, cx+r, cy+r], fill=255)
md.polygon([(cx - tx, cy + ty), (cx, 1660), (cx + tx, cy + ty)], fill=255)
g = from_mask(outline_of(round_mask(m, 20))); d = ImageDraw.Draw(g)
star(d, cx, cy, 210)
finish(g, 'maps')
# Browser: globe
g, d = new()
cx, cy, r = 1024, 1024, 560
d.ellipse([cx-r, cy-r, cx+r, cy+r], outline=GOLD, width=W)
d.ellipse([cx-r*0.45, cy-r, cx+r*0.45, cy+r], outline=GOLD, width=70)
d.line([(cx-r, cy), (cx+r, cy)], fill=GOLD, width=70)
for k in (-0.5, 0.5):
    yy = cy + r*k; hw = r*math.sqrt(1-k*k)
    d.line([(cx-hw, yy), (cx+hw, yy)], fill=GOLD, width=60)
finish(g, 'browser')
# Messages: bubble
g, d = new()
d.rounded_rectangle([430, 520, 1620, 1330], 330, outline=GOLD, width=W)
d.polygon([(620, 1260), (560, 1600), (900, 1310)], fill=GOLD)
for x in (760, 1025, 1290): d.ellipse([x-80, 845, x+80, 1005], fill=GOLD)
finish(g, 'messages')
# Camera
g, d = new()
d.rounded_rectangle([400, 640, 1650, 1480], 200, outline=GOLD, width=W)
d.rounded_rectangle([780, 470, 1270, 700], 80, fill=GOLD)
d.ellipse([1024-300, 1060-300, 1024+300, 1060+300], outline=GOLD, width=W)
crescent(g, 1024, 1060, 150)
d = ImageDraw.Draw(g); d.ellipse([1430, 760, 1530, 860], fill=GOLD)
finish(g, 'camera')
# Gallery: frame with mountains + moon
g, d = new()
d.rounded_rectangle([430, 470, 1620, 1580], 160, outline=GOLD, width=W)
line(d, [(560, 1380), (880, 980), (1110, 1250), (1260, 1090), (1490, 1380)], 80)
crescent(g, 1300, 780, 150)
finish(g, 'gallery')
# Settings: gear
g, d = new()
cx = cy = 1024
for i in range(8):
    a = math.pi/4*i
    pts = [(cx + R*math.cos(a+da), cy + R*math.sin(a+da)) for R, da in ((470, -0.2), (640, -0.13), (640, 0.13), (470, 0.2))]
    d.polygon(pts, fill=GOLD)
d.ellipse([cx-500, cy-500, cx+500, cy+500], outline=GOLD, width=130)
d.ellipse([cx-190, cy-190, cx+190, cy+190], outline=GOLD, width=W)
finish(g, 'settings')
# Clock: face with moon
g, d = new()
d.ellipse([440, 440, 1608, 1608], outline=GOLD, width=W)
line(d, [(1024, 1024), (1024, 680)], 80); line(d, [(1024, 1024), (1270, 1150)], 80)
for i in range(12):
    a = math.pi/6*i; d.ellipse([1024+470*math.cos(a)-30, 1024+470*math.sin(a)-30, 1024+470*math.cos(a)+30, 1024+470*math.sin(a)+30], fill=GOLD)
finish(g, 'clock')
# Calendar
g, d = new()
d.rounded_rectangle([450, 560, 1600, 1600], 150, outline=GOLD, width=W)
d.line([(450, 860), (1600, 860)], fill=GOLD, width=W)
for x in (760, 1290): d.rounded_rectangle([x-45, 400, x+45, 700], 45, fill=GOLD)
star(d, 1024, 1230, 230)
finish(g, 'calendar')
# Mail
g, d = new()
d.rounded_rectangle([400, 620, 1650, 1450], 120, outline=GOLD, width=W)
d.line([(470, 700), (1024, 1130), (1580, 700)], fill=GOLD, width=W, joint='curve')
finish(g, 'mail')
# Music
g, d = new()
d.ellipse([520, 1250, 880, 1560], fill=GOLD); d.ellipse([1130, 1130, 1490, 1440], fill=GOLD)
d.line([(840, 1400), (840, 560)], fill=GOLD, width=W); d.line([(1450, 1280), (1450, 440)], fill=GOLD, width=W)
d.polygon([(800, 520), (1490, 400), (1490, 620), (800, 740)], fill=GOLD)
finish(g, 'music')
# Weather: moon + cloud
g, d = new()
crescent(g, 900, 820, 330)
d = ImageDraw.Draw(g)
for (x, y, r) in ((880, 1260, 230), (1150, 1130, 300), (1420, 1280, 210)): d.ellipse([x-r, y-r, x+r, y+r], fill=GOLD)
d.rounded_rectangle([650, 1250, 1630, 1490], 120, fill=GOLD)
finish(g, 'weather')
# Contacts
g, d = new()
d.ellipse([824, 470, 1224, 870], outline=GOLD, width=W)
d.arc([520, 1000, 1528, 2000], 180, 360, fill=GOLD, width=W)
d.line([(520, 1500), (1528, 1500)], fill=GOLD, width=W)
finish(g, 'contacts')
# preview sheet
names = ['phone','maps','browser','messages','camera','gallery','settings','clock','calendar','mail','music','weather','contacts']
sheet = Image.new('RGBA', (6*220+20, 3*220+20), (12, 10, 26, 255))
for i, n in enumerate(names):
    im = Image.open(f'/tmp/icons/{n}.png').resize((200, 200), Image.LANCZOS)
    m = Image.new('L', (200, 200)); ImageDraw.Draw(m).rounded_rectangle([0, 0, 199, 199], 60, fill=255)
    sheet.paste(im, (20 + (i % 6)*220, 20 + (i // 6)*220), m)
sheet.save('/tmp/icons/sheet.png')
