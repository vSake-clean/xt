# silly_horse.py  -  uzycie:  python3 src/silly_horse.py wynik.mp4
# "Silly horse": czarny skoczek z naszej planszy chess.com w czapce ze smiglem i z teczowym lizakiem (mem, ktory pokazal
# uzytkownik), w editcie w stylu tweenslop. Postac, tla (sloneczne zaslony, promienie, korytarz, olej) i wlasna glupkowata
# piosenka (kazoo, ukulele, gwizdek suwakowy, phonk 140 BPM) - wszystko z kodu. Bez napisow.
import os, sys, math, subprocess
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage, signal
import slop
from slop import W, H, SR, place, back, squash, rays, hallway, oil, tint, TINTS, zoom_punch, env, bp
from assets import sprites as SPR

OUT = sys.argv[1]
FPS = 30
BPM = 140.0; B = 60 / BPM; S16 = B / 4
DROP = 6 * B
SEC = [DROP + 4 * B * k for k in range(6)]
END = SEC[5]
DUR = END + 3 * B
NF = int(round(DUR * FPS))

# =============================== 1. postac ===============================
K = 540                                   # skoczek 540 px
PL, PT, PR, PB = 90, 80, 30, 30          # marginesy na lizak (lewo) i smiglo (gora)
CW, CH = PL + K + PR, PT + K + PB
def X(kx): return PL + kx * K
def Y(ky): return PT + ky * K
INK = (28, 28, 28, 255)

def knight_img():
    rgb, a = SPR['bN']
    im = Image.fromarray(np.dstack([rgb, a * 255]).clip(0, 255).astype(np.uint8), 'RGBA').resize((K, K), Image.LANCZOS)
    al = np.asarray(im.getchannel('A')).astype(float) / 255
    a2 = np.clip((al - .5) * 6 + .5, 0, 1)
    arr = np.asarray(im).astype(float).copy()
    edge = ~ndimage.binary_erosion(a2 > .9, iterations=3)           # pas krawedzi: ciemny kontur zamiast zieleni z planszy
    arr[edge, :3] = (40, 40, 40)
    arr[..., 3] = a2 * 255
    return Image.fromarray(arr.clip(0, 255).astype(np.uint8), 'RGBA').filter(ImageFilter.UnsharpMask(3, 120, 2))

def cap_layer():                          # czapka: kopula z 3 klinow (zolty, niebieski, zielony) + czerwony daszek
    lay = Image.new('RGBA', (CW, CH), (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
    # daszek (pod kopula), lekko w dol z przodu
    vc, vr = (X(.33), Y(.235)), (.165 * K, .052 * K)
    pts = [(vc[0] + vr[0] * math.cos(a_) * math.cos(-.12) - vr[1] * math.sin(a_) * math.sin(-.12),
            vc[1] + vr[0] * math.cos(a_) * math.sin(-.12) + vr[1] * math.sin(a_) * math.cos(-.12)) for a_ in np.linspace(0, 2 * math.pi, 60)]
    d.polygon(pts, fill=(222, 34, 40, 255), outline=INK, width=6)
    under = [(x, y) for x, y in pts if y > vc[1] + 2]
    if len(under) > 2: d.line(under, fill=(160, 18, 26, 255), width=7)
    # kopula: polkula, kliny wedlug "dlugosci geograficznej"
    cx, cy, rx, ry = X(.5), Y(.25), .165 * K, .2 * K
    yy, xx = np.mgrid[0:CH, 0:CW].astype(float)
    v = (cy - yy) / ry; cl = np.sqrt(np.clip(1 - v ** 2, 1e-6, 1))
    sl = (xx - cx) / (rx * cl)
    m = (v >= 0) & (np.abs(sl) <= 1) & (v <= 1)
    col = np.zeros((CH, CW, 4))
    for lo, hi, c in ((-1.01, -.3, (255, 221, 0)), (-.3, .3, (30, 144, 230)), (.3, 1.01, (40, 175, 60))):
        sel = m & (sl >= lo) & (sl < hi)
        col[sel, :3] = c
    shade = (.78 + .3 * cl * (1 - .35 * (sl + .6) ** 2).clip(.4, 1))[..., None]          # swiatlo z lewej gory
    col[..., :3] = np.clip(col[..., :3] * shade, 0, 255); col[m, 3] = 255
    seam = m & ((np.abs(sl + .3) < .035 / cl) | (np.abs(sl - .3) < .035 / cl))
    col[seam, :3] = 28
    ring = ndimage.binary_dilation(m, iterations=6) & ~m
    col[ring] = (28, 28, 28, 255)
    dome = Image.fromarray(col.astype(np.uint8), 'RGBA')
    lay.alpha_composite(dome)
    d = ImageDraw.Draw(lay)
    d.ellipse((cx - 9, cy - ry - 9, cx + 9, cy - ry + 9), fill=(222, 34, 40, 255), outline=INK, width=4)   # guzik
    return lay

def candy_img(R=76):                      # teczowy lizak (spirala)
    n = 2 * R + 10
    yy, xx = np.mgrid[0:n, 0:n].astype(float) - n / 2
    r = np.hypot(xx, yy); th = np.arctan2(yy, xx)
    pal = np.array([(235, 40, 45), (255, 140, 0), (255, 225, 30), (70, 200, 70), (40, 190, 235), (60, 90, 230), (255, 120, 190), (255, 255, 255)], float)
    idx = (np.floor((th / (2 * math.pi) + .9 * (r / R) ** .8) * 8) % 8).astype(int)     # wiatraczek: ok. pol obrotu od srodka
    rgb = pal[idx] * (1 - .18 * (r / R) ** 2)[..., None]
    a = np.where(r <= R, 255, 0); rgb[(r > R - 6) & (r <= R)] = 28
    sw = (np.abs(((th / (2 * math.pi) + .9 * (r / R) ** .8) * 8) % 1) < .05) & (r < R - 6) & (r > 6)
    rgb[sw] = rgb[sw] * .55                                                               # cienkie kreski miedzy kolorami
    return Image.fromarray(np.dstack([rgb, a]).clip(0, 255).astype(np.uint8), 'RGBA')

KNIGHT = knight_img()
STATIC = Image.new('RGBA', (CW, CH), (0, 0, 0, 0)); STATIC.alpha_composite(KNIGHT, (PL, PT))
STATIC.alpha_composite(cap_layer())
CANDY = candy_img()
APEX = (X(.5), Y(.25) - .2 * K)

def horse(t, rev, lick=0.0, candy_rot=0.0, tongue=0.0):
    """rev = obroty smigla (liczba), lick 0..1 = lizak przy pysku."""
    im = STATIC.copy(); d = ImageDraw.Draw(im)
    dx, dy = .07 * K * lick, -.02 * K * lick
    CX0, CY0 = X(.09) + dx, Y(.55) + dy                         # srodek lizaka (przy pysku)
    s0, s1 = (CX0, CY0), (X(.33) + dx * .3, Y(.86))
    d.line((s0, s1), fill=INK, width=20); d.line((s0, s1), fill=(250, 250, 250, 255), width=12)
    d.ellipse((s1[0] - 9, s1[1] - 9, s1[0] + 9, s1[1] + 9), fill=(250, 250, 250, 255), outline=INK, width=3)
    if tongue > .05:                                  # jezor lize lizaka
        mx_, my_ = X(.2), Y(.56)
        tx, ty = mx_ - .07 * K * tongue, my_ - .01 * K * tongue
        d.line((mx_, my_, tx, ty), fill=(240, 105, 140, 255), width=22)
        d.ellipse((tx - 11, ty - 11, tx + 11, ty + 11), fill=(240, 105, 140, 255))
    c = CANDY.rotate(candy_rot, resample=Image.BICUBIC)
    im.alpha_composite(c, (int(CX0 - c.width / 2), int(CY0 - c.height / 2)))
    # smiglo: trzonek w paski + dwie lopatki obracajace sie wokol osi pionowej
    ax, ay = APEX; top = ay - .075 * K
    for k, colr in enumerate(((222, 34, 40), (255, 221, 0), (40, 175, 60))):
        y0 = ay - (k + 1) * (ay - top) / 3
        d.rectangle((ax - 6, y0, ax + 6, y0 + (ay - top) / 3), fill=colr + (255,), outline=INK, width=2)
    span, th = .14 * K, .03 * K
    speed = rev  # tylko faza
    ph = 2 * math.pi * rev
    blades = [(math.cos(ph), math.sin(ph) > 0), (math.cos(ph + math.pi), math.sin(ph + math.pi) > 0)]
    for cosv, front in sorted(blades, key=lambda b_: b_[1]):          # tylna lopatka najpierw
        L = span * cosv
        x0, x1 = sorted((ax, ax + L))
        if x1 - x0 < 4: x0, x1 = ax - 2, ax + 2
        d.ellipse((x0, top - th, x1, top + th), fill=(40, 110, 230, 255) if front else (30, 80, 180, 255), outline=INK, width=4)
    d.ellipse((ax - 8, top - 8, ax + 8, top + 8), fill=(40, 110, 230, 255), outline=INK, width=3)
    return im

def horse_blur(t, rev_rate, rev, **kw):   # szybkie smiglo: polprzezroczysty dysk zamiast pojedynczych lopatek
    im = horse(t, rev, **kw)
    if rev_rate > 5:
        lay = Image.new('RGBA', im.size, (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
        ax, ay = APEX; top = ay - .075 * K; span = .14 * K
        d.ellipse((ax - span, top - .035 * K, ax + span, top + .035 * K), fill=(60, 130, 240, 110))
        im.alpha_composite(lay)
    return im

# =============================== 2. tla ===============================
hw, hh = W // 2, H // 2
YY, XX = np.mgrid[0:hh, 0:hw].astype(float)
def curtains(t):                          # sloneczne zaslony: faldy + cien ramy okna + cieple swiatlo
    sway = 6 * np.sin(t * 1.3 + YY / 140)
    x = XX + sway
    f = (np.sin(2 * np.pi * x / 78 + 1.3) * .55 + np.sin(2 * np.pi * x / 131 + .4) * .35 + np.sin(2 * np.pi * x / 47 + 2.2) * .2)
    f = np.tanh(f * 1.3)
    light = .82 + .17 * f
    sun = np.exp(-(((XX - hw * .55) / (hw * .6)) ** 2 + ((YY - hh * .35) / (hh * .55)) ** 2))
    frame_ = np.ones_like(XX)
    for yb in (.36, .74):
        frame_ -= .14 * np.exp(-((YY - hh * yb) / 10) ** 2)
    for xb in (.32, .72):
        frame_ -= .12 * np.exp(-((XX - hw * xb + 8 * np.sin(YY / 90)) / 9) ** 2)
    base = np.array([226, 196, 146.]); hi = np.array([255, 242, 205.])
    img = base * light[..., None] * (frame_[..., None]) + (hi - base) * (sun[..., None] * .55) * light[..., None]
    img = img * (1 - .18 * (YY / hh) ** 2)[..., None]
    return slop.up(img)

# =============================== 3. muzyka ===============================
def kazoo(f, dur, g=1.0):
    n = int(dur * SR); t = np.arange(n) / SR
    ph = np.cumsum(f * 2 ** (.3 * np.sin(2 * np.pi * 5.5 * t) * np.clip(t / .15, 0, 1) / 12)) / SR
    saw = 2 * (ph % 1) - 1
    out = signal.sosfilt(bp(500, 900), saw) + .7 * signal.sosfilt(bp(1100, 1700), saw) + .4 * signal.sosfilt(bp(2400, 3100), saw)
    a = np.minimum(1, t / .015) * np.clip((dur - t) / .03, 0, 1)
    return np.tanh(3 * out) * a * .32 * g
def pluck(f, dur=.7):
    n = int(dur * SR); t = np.arange(n) / SR
    return sum(np.sin(2 * np.pi * h * f * t) * np.exp(-t * (4 + h * 5)) / h for h in range(1, 7)) * .35
def strum(fs, t0, mx_, g=1.0):
    for i, f in enumerate(fs): mx_.put(pluck(f), t0 + i * .014, g)
def slide(f0, f1, dur):
    n = int(dur * SR); t = np.arange(n) / SR
    f = f0 * (f1 / f0) ** (t / dur) * 2 ** (.15 * np.sin(2 * np.pi * 6 * t) / 12)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.minimum(1, t / .02) * np.clip((dur - t) / .04, 0, 1) * .35
def slurp(dur=.16):
    n = int(dur * SR); t = np.arange(n) / SR; x = slop.noise(n); out = np.zeros(n); blk = 256
    for i in range(0, n, blk):
        fc = 2600 * (600 / 2600) ** (i / n); out[i:i + blk] = signal.sosfilt(bp(fc * .8, fc * 1.25), x[i:i + blk])
    return out * env(n, .005, dur * .4) * 1.4

mx = slop.Mix(DUR)
F, A, C5, Bb, G, D5, E = 349.2, 440.0, 523.3, 466.2, 392.0, 587.3, 329.6
INTRO = [F, A, C5, A, Bb, A, G, F, G, A, G, C5]
for k, f in enumerate(INTRO):                                     # wstep: kazoo + ukulele
    mx.put(kazoo(f, B / 2 * .92, .9 if k % 2 == 0 else .7), k * B / 2)
CH_F, CH_Bb, CH_C = (174.6, 220.0, 261.6, 349.2), (233.1, 293.7, 349.2, 466.2), (196.0, 261.6, 329.6, 392.0)
for k, ch in enumerate((CH_F, CH_F, CH_Bb, CH_Bb, CH_C, CH_C)):
    strum(ch, k * B, mx, .8)
mx.put(slide(400, 1800, B * .95), DROP - B)                       # smiglo sie rozkreca
mx.put(slop.riser(3 * B), DROP - 3 * B, .6)
R = 43.65
F1, Bb1, C2 = R, R * 2 ** (5 / 12), R * 2 ** (7 / 12)
KICK = [1, 0, 0, 1, 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 0]
TOM = [0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0]
BASS = [(F1, None), (F1, C2), (Bb1, None), (C2, F1 * 2)]
BELL = [F * 2, 0, 0, A * 2, 0, 0, C5 * 2, 0, Bb * 2, 0, 0, A * 2, 0, G * 2, 0, 0]
RIFF = [(0, F), (3, A), (6, C5), (8, D5), (10, C5), (13, A)]
for bar in range(5):
    t0 = SEC[bar]; stop = bar == 2
    mx.put(slop.crash(), t0, .8 if bar in (0, 3) else .35)
    if bar == 0: mx.put(slop.boing(.45, 160), t0, 1.0)
    for s in range(16):
        ts = t0 + s * S16
        if stop and s >= 12: continue
        if KICK[s]:
            mx.put(slop.kick(), ts); bn, gl = BASS[bar % 4]; mx.put(slop.bass808(bn, S16 * 3.2, gl), ts)
        if TOM[s]: mx.put(slop.tom(250), ts)
        if s in (4, 12): mx.put(slop.clap(), ts)
        mx.put(slop.hat(open_=(s % 8 == 6)), ts, 1.0 if s % 4 == 2 else .5)
        if bar in (1, 4) and BELL[s]: mx.put(slop.cowbell(BELL[s]), ts)
        if bar in (0, 3):
            for rs, rf in RIFF:
                if s == rs: mx.put(kazoo(rf, S16 * 1.8, .85), ts)
        if bar == 2 and s % 2 == 1: mx.put(slop.clop(820 + 80 * (s % 4)), ts, .8)
        if bar == 3 and s in (0, 4, 8, 12): mx.put(slurp(), ts + S16 * .5, .9)
    if stop:
        mx.put(slop.neigh(.9, 1200), t0 + 12 * S16, 1.0)
for ts in (END, END + B):
    mx.put(slop.kick(), ts); mx.put(slop.bass808(F1, B * 1.4), ts); mx.put(slop.crash(), ts, .5)
mx.put(slide(300, 2400, 2.2 * B), END + .6 * B, 1.1)               # odlot na smigle
WAV = OUT + '.wav'
mx.save(WAV)

# =============================== 4. klatki ===============================
def rev_at(t):                                     # obroty smigla: wolno, rozkrecanie przed dropem, szybko po dropie
    if t < DROP - B: return 1.5 * t, 1.5
    if t < DROP: u = t - (DROP - B); return 1.5 * (DROP - B) + 1.5 * u + 9 * u * u / B, 1.5 + 18 * u / B
    return 1.5 * (DROP - B) + 1.5 * B + 9 * B + 12 * (t - DROP), 12.0

def frame(fi):
    t = fi / FPS
    rev, rate = rev_at(t)
    hz = lambda **kw: horse_blur(t, rate, rev, **kw)
    if t < DROP:                                   # wstep: kolysze sie na zaslonach
        base = curtains(t)
        lift = 90 * max(0.0, (t - (DROP - B)) / B) ** 2
        place(base, hz(candy_rot=-t * 40), W * .53, H * .5 - 12 * abs(math.sin(t / B * math.pi)) - lift, 1.6, 1.6, 5 * math.sin(t * 2.2))
        if t > DROP - B: base = zoom_punch(base, 1 + .15 * (t - (DROP - B)) / B)
        return np.asarray(base.convert('RGB'))
    k = int(math.floor((t - DROP) / B)); u = (t - DROP - k * B) / B
    sec = min(int((t - DROP) // (4 * B)), 5)
    sx, sy = squash(u)
    if sec == 0:                                   # zaslony: podskoki + latajace kopie
        base = curtains(t)
        small = hz(candy_rot=-t * 200)
        for j in range(4):
            p = ((t - DROP) * .5 + j * .27) % 1.2 - .1
            place(base, small, W * (1.1 - p * 1.25), H * (.85 - p * .75) + 60 * math.sin(t * 3 + j), .38, .38, (t * 260 + j * 90) % 360)
        place(base, hz(candy_rot=-t * 200), W / 2, H * .55 - 170 * abs(math.sin(u * math.pi)), 1.45 * sx, 1.45 * sy, 8 * math.sin(u * 2 * math.pi))
    elif sec == 1:                                 # kalejdoskop 8 konikow w czapkach
        col = TINTS[k % len(TINTS)]
        base = rays(t, col, tuple(int(c * .5) for c in col), 16)
        g = 45 * k + 45 * back(u / .4); h_ = hz(candy_rot=t * 300)
        for i in range(8):
            ang = math.radians(g + 45 * i)
            place(base, h_, W / 2 + 410 * math.cos(ang), H / 2 + 410 * math.sin(ang), .5 * sx, .5 * sy, -(g + 45 * i) - 90)
        place(base, h_, W / 2, H / 2, .8 * sy, .8 * sx, (t - SEC[1]) * 220)
    elif sec == 2:                                 # parada w korytarzu, ostatni bit zamrozony
        base = hallway(t)
        tt = min(t, SEC[2] + 3 * B)
        uu = ((tt - DROP) / B) % 1; h_ = hz(candy_rot=-tt * 120)
        for i in range(6):
            ph = (uu + i * .5) % 1; hop = abs(math.sin(ph * math.pi))
            x = ((tt - SEC[2]) * 280 + i * 240) % (W + 420) - 210
            place(base, h_, x, H * .8 - 230 * hop, .55, .55 * (1 + .15 * (1 - hop)), 10 * math.sin(tt * 9 + i), flip=True)
        place(base, h_, W / 2, H * .5, 1.1 * sx, 1.1 * sy, 18 * math.sin(uu * 2 * math.pi))
    elif sec == 3:                                 # olej: wielki konik liza lizaka na kazdy bit
        base = oil(t)
        lick = math.exp(-((u - .55) / .2) ** 2)
        big = hz(lick=lick, tongue=lick, candy_rot=-t * 60)
        for i in range(4):
            ang = t * 2.2 + i * math.pi / 2
            place(base, hz(candy_rot=t * 400), W / 2 + 430 * math.cos(ang), H * .5 + 650 * math.sin(ang), .36, .36, math.degrees(ang))
        sh = 18 * math.exp(-u * 6)
        place(base, big, W * .55 + sh * math.sin(t * 80), H * .5 + sh * math.cos(t * 70), 1.85 * sx, 1.85 * sy, 6 * math.sin(t * 7))
    elif sec == 4:                                 # mnozenie 1-2-4-8, co bit inne tlo
        j = k % 4
        base = [curtains(t), rays(t, (255, 150, 60), (150, 60, 200), 12), hallway(t), oil(t)][j]
        n = [1, 2, 4, 8][j]; cols = [1, 2, 2, 2][j]; rows = n // cols; sc = [1.4, 1.0, .78, .56][j]
        h_ = hz(candy_rot=t * 300)
        for i in range(n):
            place(base, h_, W * (i % cols + .5) / cols, H * (.12 + .76 * (i // cols + .5) / rows), sc * sx, sc * sy,
                  360 * back(u / .5) if j == 0 else 15 * math.sin(t * 8 + i), flip=(i + k) % 2 == 1)
        base = tint(base, TINTS[(k + 1) % len(TINTS)], .28)
    else:                                          # koniec: odlatuje na smigle w gore, zostaja zaslony
        v = (t - END) / (DUR - END)
        base = curtains(t)
        up = max(0.0, (v - .2) / .8)
        place(base, hz(candy_rot=-t * 80), W * .53 + 60 * math.sin(t * 6) * up, H * .5 - 1900 * up ** 1.6, 1.5, 1.5, 8 * math.sin(t * 5) * up)
    base = zoom_punch(base, 1 + .08 * math.exp(-u * 9))
    fr = np.asarray(base.convert('RGB')).astype(float)
    tb = (t - DROP) % (4 * B)
    if tb < .14 and t < END: fr = fr + (255 - fr) * (1 - tb / .14)
    return np.clip(fr, 0, 255).astype(np.uint8)

if os.environ.get('POSTAC'):                         # tylko postac na zaslonach (do porownania z memem)
    Image.fromarray(frame(int(1.0 * FPS))).save(OUT + '_postac.png'); os.remove(WAV); sys.exit(0)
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
