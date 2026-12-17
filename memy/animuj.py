# Czysty kot ze screena + GIF z machającym ogonem
import sys, math
import numpy as np
from PIL import Image
src = Image.open(sys.argv[1]).convert("L")
kot = src.crop((0, 885, 1080, 1575))
PAD = 70
a = np.full((kot.height + 2*PAD, kot.width + 2*PAD), 255, np.float32)
k = np.asarray(kot, np.float32)
k = np.clip((k - 60) * 255 / (190 - 60), 0, 255)  # czyste biale tlo, czarne linie
a[PAD:-PAD, PAD:-PAD] = k
Image.fromarray(a.astype(np.uint8)).save("kot.png")

H, W = a.shape
SEAM = 872 + PAD               # wszystko na prawo od tej kolumny to ogon
px, py = SEAM, 515 + PAD       # punkt zaczepienia ogona
tail = a.copy(); tail[:, :SEAM] = 255
base = a.copy(); base[:, SEAM:] = 255
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
dx, dy = xx - px, yy - py
r = np.hypot(dx, dy)
w = np.clip(dx / 190, 0, 1) ** 1.4   # im dalej od nasady, tym mocniej się wygina

def sample(img, x, y):
    x0 = np.clip(np.floor(x).astype(int), 0, W-2); y0 = np.clip(np.floor(y).astype(int), 0, H-2)
    fx = np.clip(x - x0, 0, 1); fy = np.clip(y - y0, 0, 1)
    v = (img[y0, x0]*(1-fx)*(1-fy) + img[y0, x0+1]*fx*(1-fy)
         + img[y0+1, x0]*(1-fx)*fy + img[y0+1, x0+1]*fx*fy)
    out = (x < 0) | (x > W-1) | (y < 0) | (y > H-1)
    v[out] = 255
    return v

klatki = []
N = 16
for i in range(N):
    kat = math.radians(14) * math.sin(2*math.pi*i/N) * w
    c, s = np.cos(-kat), np.sin(-kat)
    sx = px + dx*c - dy*s; sy = py + dx*s + dy*c
    t = sample(tail, sx, sy)
    f = np.minimum(base, t)
    klatki.append(Image.fromarray(f.astype(np.uint8)).convert("P"))
klatki[0].save("kot.gif", save_all=True, append_images=klatki[1:], duration=60, loop=0, optimize=True)
print("ok", W, H)
