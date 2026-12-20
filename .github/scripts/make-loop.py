"""Turns rendered frames into a seamless 15 second loop: the last second fades into the first."""
import os, subprocess, sys, tempfile
from PIL import Image
src, out = sys.argv[1], sys.argv[2]
names = sorted(f for f in os.listdir(src) if f.endswith('.jpg'))
fade = 30
n = len(names) - fade
tmp = tempfile.mkdtemp()
for i in range(n):
    im = Image.open(os.path.join(src, names[i])).convert('RGB')
    if i < fade:
        tail = Image.open(os.path.join(src, names[n + i])).convert('RGB')
        im = Image.blend(tail, im, (i + 1) / (fade + 1))
    im.save(os.path.join(tmp, 'g%04d.jpg' % i), quality=95)
subprocess.run(['ffmpeg', '-y', '-framerate', '30', '-i', os.path.join(tmp, 'g%04d.jpg'),
                '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', '17', '-preset', 'slow',
                '-movflags', '+faststart', out], check=True)
