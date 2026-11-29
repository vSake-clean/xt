# koniki.py  -  uzycie:  python3 src/koniki.py wynik.mp4
# Glupiutki edit w stylu tweenslop o konikach (skoczkach z naszej planszy chess.com): trzesace sie oczy ("googly eyes"),
# jezor, skoki ruchem konika (L) po szachownicy, kalejdoskop, parada w korytarzu, wielka glowa, mnozenie sie co bit.
# Wlasny utwor (phonk/funk 140 BPM + stukot kopyt, "boing", rzenie) i tla z kodu. Bez napisow.
import os, sys, math, subprocess
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage
import slop
from slop import W, H, place, back, squash, rays, hallway, oil, mosaic, tint, TINTS, zoom_punch
from assets import sprites as SPR, empty as EMPTY, S as SQ

OUT = sys.argv[1]
FPS = 30
BPM = 140.0; B = 60 / BPM; S16 = B / 4
DROP = 6 * B
SEC = [DROP + 4 * B * k for k in range(6)]
END = SEC[5]
DUR = END + 3 * B
NF = int(round(DUR * FPS))

# =============================== 1. muzyka ===============================
mx = slop.Mix(DUR)
Fmaj = [349.2, 440.0, 523.3, 587.3, 523.3, 440.0, 392.0, 440.0]               # zabawkowa melodia (F-dur)
for k in range(12):                                                         # wstep: pozytywka + galop kopyt
    mx.put(slop.musicbox(Fmaj[k % 8] * 2, .5), k * B / 2, .7 if k % 2 == 0 else .45)
for b_ in range(6):
    for s, g, f in ((0, .9, 900), (1, .55, 760), (3, .75, 820)):            # "pa-ta-TAM" galop
        mx.put(slop.clop(f), b_ * B + s * S16, g)
mx.put(slop.riser(4 * B), DROP - 4 * B, .8)
mx.put(slop.neigh(1.1), DROP - .05, .95)
R = 43.65
F1, Ab1, C2, Db2, Eb2 = R, R * 2 ** (3 / 12), R * 2 ** (7 / 12), R * 2 ** (8 / 12), R * 2 ** (10 / 12)
MEL = [349.2, 415.3, 523.3, 466.2, 415.3, 349.2, 311.1, 349.2]
KICK = [1, 0, 0, 1, 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 0]
TOM = [0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0]
BASS = [(F1, None), (F1, Ab1), (Db2, None), (Eb2, C2)]
BELL = [MEL[0] * 2, 0, 0, MEL[1] * 2, 0, 0, MEL[3] * 2, 0, MEL[0] * 2, 0, 0, MEL[1] * 2, 0, MEL[2] * 2, 0, 0]
for bar in range(5):
    t0 = SEC[bar]; stop = bar == 2
    mx.put(slop.crash(), t0, .8 if bar in (0, 3) else .35)
    for s in range(16):
        ts = t0 + s * S16
        if stop and s >= 12: continue
        if KICK[s]:
            mx.put(slop.kick(), ts); bn, gl = BASS[bar % 4]; mx.put(slop.bass808(bn, S16 * 3.2, gl), ts)
        if TOM[s]: mx.put(slop.tom(240), ts)
        if s in (4, 12): mx.put(slop.clap(), ts)
        mx.put(slop.hat(open_=(s % 8 == 6)), ts, 1.0 if s % 4 == 2 else .5)
        if bar in (1, 3, 4) and BELL[s]: mx.put(slop.cowbell(BELL[s]), ts)
        if bar == 0 and s % 4 == 0: mx.put(slop.boing(.3, 170 + 30 * (s // 4)), ts + S16 * .5, .9)   # skoki ruchem konika
        if bar == 2 and s % 2 == 1: mx.put(slop.clop(820 + 80 * (s % 4)), ts, .8)                  # parada: kopyta
        if bar == 3 and s in (2, 6, 10, 14): mx.put(slop.vox('i', MEL[(s // 4) % 8] * 1.5, S16 * 1.5), ts, .7)
        if bar >= 3 and s in (0, 3, 6, 10, 13): mx.put(slop.lead(MEL[(s + bar * 3) % 8], S16 * 2.2, -2), ts, .8)
    if stop:
        mx.put(slop.neigh(.9, 1200), t0 + 12 * S16, 1.0)
for k, ts in enumerate((END, END + B)):
    mx.put(slop.kick(), ts); mx.put(slop.bass808(F1, B * 1.4), ts); mx.put(slop.crash(), ts, .5)
mx.put(slop.boing(.4, 200), END + 1.5 * B, 1.0); mx.put(slop.neigh(.8, 1300), END + 1.9 * B, .8)
WAV = OUT + '.wav'
mx.save(WAV)

# =============================== 2. koniki ===============================
KS = 540                                              # rozmiar figury po powiekszeniu
PAD = 20
EYE = (.398, .311)                                    # oko skoczka (ulamki figury)
MOUTH = (.25, .53)                                    # pyszczek: stad wychodzi jezor

def knight_base(p):
    rgb, a = SPR[p]
    im = Image.fromarray(np.dstack([rgb, a * 255]).clip(0, 255).astype(np.uint8), 'RGBA').resize((KS, KS), Image.LANCZOS)
    al = np.asarray(im.getchannel('A')).astype(float) / 255
    im.putalpha(Image.fromarray((np.clip((al - .5) * 6 + .5, 0, 1) * 255).astype(np.uint8)))
    im = im.filter(ImageFilter.UnsharpMask(3, 120, 2))
    out = Image.new('RGBA', (KS + 2 * PAD, KS + 2 * PAD), (0, 0, 0, 0))
    m = np.zeros((out.height, out.width), bool); m[PAD:PAD + KS, PAD:PAD + KS] = np.asarray(im.getchannel('A')) > 100
    ring = ndimage.binary_dilation(m, iterations=11)
    sh = Image.fromarray((ring * 140).astype(np.uint8)).filter(ImageFilter.GaussianBlur(10))
    out.paste((0, 0, 0, 255), (6, 10), sh)
    out.paste((255, 255, 255, 255), (0, 0), Image.fromarray((ring * 255).astype(np.uint8)))
    out.alpha_composite(im, (PAD, PAD))
    return out
BASE = {'w': knight_base('wN'), 'b': knight_base('bN')}

def knight(col, t, phase=0.0, jig=1.0, look=(0.0, 0.0), blink=0.0, wink=0.0, tongue=0.0, eyes=1.0):
    """Konik z trzesacymi sie oczami (dwoje, jak naklejane) i opcjonalnym jezorem."""
    im = BASE[col].copy(); d = ImageDraw.Draw(im)
    ex, ey = PAD + EYE[0] * KS, PAD + EYE[1] * KS
    r0 = KS * .075 * eyes
    for i, (ox, oy, rs) in enumerate(((0, 0, 1.0), (KS * .085 * eyes, -KS * .012, .86))):
        r = r0 * rs; cx, cy = ex + ox, ey + oy
        closed = blink if i == 0 else max(blink, wink)
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(255, 255, 255, 255), outline=(25, 25, 25, 255), width=max(3, int(r * .14)))
        if closed > .5:
            d.line((cx - r * .8, cy, cx + r * .8, cy), fill=(25, 25, 25, 255), width=max(3, int(r * .2)))
            continue
        jx = jig * math.sin(t * 19 + phase + i * 1.7) + look[0]
        jy = jig * math.cos(t * 23 + phase * 1.3 + i) * .8 + look[1]
        L = math.hypot(jx, jy); s = min(1.0, 1 / max(L, 1e-6)) if L > 1 else 1.0
        pr = r * .48; px, py = cx + jx * s * (r - pr - 2), cy + jy * s * (r - pr - 2)
        d.ellipse((px - pr, py - pr, px + pr, py + pr), fill=(15, 15, 15, 255))
        d.ellipse((px - pr * .35 + pr * .3, py - pr * .35 - pr * .3, px + pr * .1 + pr * .3, py + pr * .1 - pr * .3), fill=(255, 255, 255, 230))
    if tongue > .02:                                  # jezor: rozowy, w dol i w lewo z pyszczka
        mx_, my_ = PAD + MOUTH[0] * KS, PAD + MOUTH[1] * KS
        Lt = KS * .2 * tongue; wdt = KS * .075
        ang = math.radians(115 + 12 * math.sin(t * 15))
        tx, ty = mx_ + Lt * math.cos(ang), my_ + Lt * math.sin(ang)
        d.line((mx_, my_, tx, ty), fill=(240, 105, 140, 255), width=int(wdt))
        d.ellipse((tx - wdt / 2, ty - wdt / 2, tx + wdt / 2, ty + wdt / 2), fill=(240, 105, 140, 255))
        d.line((mx_, my_, (mx_ + tx) / 2 + 2, (my_ + ty) / 2), fill=(200, 70, 100, 255), width=3)
    return im

# szachownica z gory (do skokow L)
_b = Image.fromarray(np.clip(np.asarray(EMPTY), 0, 255).astype(np.uint8)).convert('RGBA')
BOARD = Image.new('RGBA', (3 * _b.width, 3 * _b.height))        # 3x3 plansze: szachownica nigdzie sie nie konczy
for i in range(3):
    for j in range(3): BOARD.paste(_b, (i * _b.width, j * _b.height))
OFF = _b.width                                                   # srodkowa plansza
def sq_center(n):
    return OFF + (ord(n[0]) - 97) * SQ + SQ / 2, OFF + (8 - int(n[1])) * SQ + SQ / 2
CAMZ = 1.45
def board_view(t):
    rot = 4 * math.sin(t * .8); cx, cy = OFF + 4.1 * SQ, OFF + 2.1 * SQ + 40 * math.sin(t * .6)   # srodek trasy skokow
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))
    a, b_, d_, e = c / CAMZ, s / CAMZ, -s / CAMZ, c / CAMZ
    img = BOARD.transform((W, H), Image.AFFINE, (a, b_, cx - a * W / 2 - b_ * H / 2, d_, e, cy - d_ * W / 2 - e * H / 2),
                          resample=Image.BICUBIC, fillcolor=(118, 150, 85, 255))
    def to_screen(bx, by):                            # punkt planszy -> ekran (odwrotnosc powyzszego)
        dx, dy = bx - cx, by - cy
        return W / 2 + CAMZ * (c * dx - s * dy), H / 2 + CAMZ * (s * dx + c * dy)
    return img, to_screen, rot
PATH_W = ['d3', 'e5', 'c6', 'd4', 'f5']               # kazdy krok to legalny ruch skoczka
PATH_B = ['f4', 'e6', 'c5', 'e4', 'f6']
PATH_W2 = ['c3', 'e2', 'f4', 'd5', 'c3']
for path in (PATH_W, PATH_B, PATH_W2):
    for a_, b2 in zip(path, path[1:]):
        dx, dy = abs(ord(a_[0]) - ord(b2[0])), abs(int(a_[1]) - int(b2[1]))
        assert {dx, dy} == {1, 2}, (a_, b2)                 # ruch L

# =============================== 3. klatki ===============================
def beat(t):
    k = int(math.floor((t - DROP) / B)); return k, (t - DROP - k * B) / B

def frame(fi):
    t = fi / FPS
    if t < DROP:                                      # wstep: konik galopuje w miejscu i sie rozglada
        base = Image.new('RGBA', (W, H), (248, 246, 240, 255))
        u = (t / B) % 1
        hop = abs(math.sin(u * math.pi)) * (18 + 10 * (t / DROP))
        look = (math.sin(t * 1.7) * .9, 0)
        blink = 1.0 if 1.15 < t < 1.25 else 0.0
        z = .95 + .12 * t / DROP
        place(base, knight('w', t, jig=.15, look=look, blink=blink), W / 2, H * .56 - hop, z, z * (1 - .04 * math.cos(u * 2 * math.pi)), 4 * math.sin(t * 3))
        if t > DROP - B:
            base = zoom_punch(base, 1 + .18 * (t - (DROP - B)) / B)
        return np.asarray(base.convert('RGB'))
    k, u = beat(t)
    sec = min(int((t - DROP) // (4 * B)), 5)
    sx, sy = squash(u)
    jig = .35 + .9 * math.exp(-u * 5)                 # oczy trzesa sie najmocniej na uderzeniu
    if sec == 0:                                      # skoki ruchem konika po szachownicy
        base, scr, rot = board_view(t)
        j = k % 4
        for path, col, ph in ((PATH_W, 'w', 0), (PATH_B, 'b', 1.5), (PATH_W2, 'w', 3)):
            a_, b2 = path[j], path[j + 1]
            e = slop.back(u / .55, 1.2) if u < .55 else 1.0
            ax, ay = sq_center(a_); bx, by = sq_center(b2)
            X, Y = scr(ax + (bx - ax) * e, ay + (by - ay) * e)
            hgt = 340 * math.sin(min(u / .55, 1) * math.pi)
            land = squash(max(0.0, u - .55) / .45) if u >= .55 else (.92, 1.1)
            sc = .85 if path is not PATH_W2 else .7
            place(base, knight(col, t, ph, jig), X, Y - SQ * CAMZ * .35 - hgt, sc * land[0], sc * land[1], -rot + 15 * math.sin(u * math.pi) * (1 if bx > ax else -1), flip=bx > ax)
    elif sec == 1:                                    # kalejdoskop osmiu konikow
        col = TINTS[k % len(TINTS)]
        base = rays(t, col, tuple(int(c * .5) for c in col), 16)
        g = 45 * k + 45 * back(u / .4)
        for i in range(8):
            ang = math.radians(g + 45 * i)
            place(base, knight('w' if i % 2 == 0 else 'b', t, i, jig), W / 2 + 400 * math.cos(ang), H / 2 + 400 * math.sin(ang),
                  .5 * sx, .5 * sy, -(g + 45 * i) - 90)
        place(base, knight('w', t, 9, jig, tongue=.6 + .4 * math.exp(-u * 4)), W / 2, H / 2, .85 * sy, .85 * sx, (t - SEC[1]) * 210)
    elif sec == 2:                                    # parada w korytarzu, na koncu stop-klatka
        base = hallway(t)
        tt = min(t, SEC[2] + 3 * B) if t > SEC[2] + 3 * B else t            # ostatni bit: zamrozenie w powietrzu
        uu = ((tt - DROP) / B) % 1
        for i in range(6):
            ph = (uu + i * .5) % 1
            hop = abs(math.sin(ph * math.pi))
            x = ((tt - SEC[2]) * 260 + i * 230) % (W + 400) - 200
            place(base, knight('w' if i % 2 == 0 else 'b', tt, i, jig, look=(1, 0)), x, H * .8 - 240 * hop, .6, .6 * (1 + .15 * (1 - hop)), 10 * math.sin(tt * 9 + i), flip=True)
        place(base, knight('b', tt, 7, jig, tongue=.5), W / 2, H * .5, 1.15 * sx, 1.15 * sy, 22 * math.sin(uu * 2 * math.pi))
    elif sec == 3:                                    # wielka glowa: ogromne oczy i "blep" jezykiem na kazdy bit
        base = oil(t)
        for i in range(4):
            ang = t * 2.2 + i * math.pi / 2
            place(base, knight('b' if i % 2 else 'w', t, i, jig), W / 2 + 430 * math.cos(ang), H * .5 + 700 * math.sin(ang) * .9, .32, .32, math.degrees(ang))
        big = knight('w', t, 2, jig * 1.6, eyes=1.6, tongue=math.exp(-u * 3.5) * 1.3)
        shake = 22 * math.exp(-u * 6)
        place(base, big, W * .62 + shake * math.sin(t * 80), H * .5 + shake * math.cos(t * 70) - 40 * abs(math.sin(u * math.pi)), 1.9 * sx, 1.9 * sy, 8 * math.sin(t * 7))
    elif sec == 4:                                    # mnozenie: 1, 2, 4, 8 konikow, co bit inne tlo
        j = k % 4
        base = [board_view(t)[0], rays(t, (255, 150, 60), (150, 60, 200), 12), hallway(t), oil(t)][j]
        n = [1, 2, 4, 8][j]
        cols = [1, 2, 2, 2][j]; rows = n // cols
        sc = [1.3, .95, .75, .55][j]
        for i in range(n):
            cx_ = W * (i % cols + .5) / cols; cy_ = H * (.15 + .7 * (i // cols + .5) / rows)
            place(base, knight('w' if (i + j) % 2 == 0 else 'b', t, i, jig, tongue=.7 if i % 3 == 0 else 0),
                  cx_, cy_, sc * sx, sc * sy, (360 * back(u / .5) if j == 0 else 18 * math.sin(t * 8 + i)), flip=(i + k) % 2 == 1)
        base = tint(base, TINTS[(k + 1) % len(TINTS)], .3)
    else:                                             # koniec: oczko i odskok, rozpad na piksele
        v = (t - END) / (DUR - END)
        base = mosaic(k, white=min(1.0, v * 1.2))
        wink = 1.0 if v > .3 else 0.0
        jump = max(0.0, (v - .5) / .5)
        place(base, knight('w', t, 0, .3, wink=wink), W / 2, H * .55 - 1600 * jump ** 2, 1.2 * (1 + .25 * jump), 1.2 * (1 - .15 * jump), 30 * jump)
    base = zoom_punch(base, 1 + .08 * math.exp(-u * 9))
    fr = np.asarray(base.convert('RGB')).astype(float)
    tb = (t - DROP) % (4 * B)
    if tb < .14: fr = fr + (255 - fr) * (1 - tb / .14)
    return np.clip(fr, 0, 255).astype(np.uint8)

if os.environ.get('PODGLAD'):
    for ts in os.environ['PODGLAD'].split(','):
        Image.fromarray(frame(int(round(float(ts) * FPS)))).save(f'{OUT}_{ts}.png')
    os.remove(WAV); sys.exit(0)

enc = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{W}x{H}',
                        '-r', str(FPS), '-i', '-', '-i', WAV, '-map', '0:v', '-map', '1:a', '-c:v', 'libx264',
                        '-preset', 'slow', '-crf', '18', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '192k',
                        '-t', f'{NF / FPS:.4f}', '-movflags', '+faststart', OUT], stdin=subprocess.PIPE)
for fi in range(NF):
    enc.stdin.write(frame(fi).tobytes())
enc.stdin.close(); enc.wait()
os.remove(WAV)
print('gotowe:', OUT, f'| {BPM:.0f} BPM, drop {DROP:.2f} s, {NF / FPS:.2f} s')
