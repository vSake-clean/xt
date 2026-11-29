# slop.py - wspolne klocki do editow w stylu tweenslop (koniki.py; tweenslop.py ma wlasna kopie):
# instrumenty syntezowane (phonk/funk), tla generowane kodem, ukladanie postaci, nakladki kolorow.
import math
import numpy as np
from PIL import Image
from scipy import signal

SR = 44100
W, H = 1080, 1920
rng = np.random.default_rng(11)

# =============================== instrumenty ===============================
def env(n, a, d):
    t = np.arange(n) / SR
    return np.minimum(1, t / max(a, 1e-4)) * np.exp(-t / d)

def sine_sweep(f0, f1, n, tau):
    t = np.arange(n) / SR
    f = f1 + (f0 - f1) * np.exp(-t / tau)
    return np.sin(2 * np.pi * np.cumsum(f) / SR)

def kick():
    n = int(.35 * SR)
    return np.tanh(3 * sine_sweep(190, 48, n, .025) * env(n, .001, .14)) * .9

def bass808(f, dur, glide=None):
    n = int(dur * SR); t = np.arange(n) / SR
    ff = np.full(n, f) if glide is None else f * (glide / f) ** np.clip(t / dur * 1.6 - .4, 0, 1)
    return np.tanh(2.6 * np.sin(2 * np.pi * np.cumsum(ff) / SR)) * env(n, .004, dur * .7) * .5

def noise(n): return rng.normal(0, 1, n)
def bp(lo, hi): return signal.butter(2, [lo, hi], 'bp', fs=SR, output='sos')
def clap():
    n = int(.22 * SR); x = signal.sosfilt(bp(900, 3500), noise(n)); e = np.zeros(n)
    for o in (0, .009, .018):
        k = int(o * SR); e[k:] += env(n - k, .0004, .01 if o < .018 else .08)
    return x * e * .9
def hat(open_=False):
    n = int((.18 if open_ else .05) * SR)
    return signal.sosfilt(signal.butter(2, 3000, 'hp', fs=SR, output='sos'), noise(n)) * env(n, .0004, .06 if open_ else .012) * .35
def tom(f=230):
    n = int(.18 * SR)
    return sine_sweep(f * 1.6, f, n, .02) * env(n, .001, .06) * .45
def cowbell(f):
    n = int(.3 * SR); t = np.arange(n) / SR
    x = np.sign(np.sin(2 * np.pi * f * t)) + np.sign(np.sin(2 * np.pi * f * 1.48 * t))
    return signal.sosfilt(bp(f * .8, min(f * 3, 20000)), x) * env(n, .001, .1) * .35
def musicbox(f, dur=.6):
    n = int(dur * SR); t = np.arange(n) / SR
    return (np.sin(2 * np.pi * f * t) + .3 * np.sin(4 * np.pi * f * t) + .1 * np.sin(6 * np.pi * f * t)) * env(n, .002, dur * .4) * .3
def clop(f=850):                              # stukniecie kopyta (lupina kokosa / drewienko)
    n = int(.08 * SR); t = np.arange(n) / SR
    body = np.sin(2 * np.pi * f * t) * env(n, .0003, .012)
    click = signal.sosfilt(bp(1500, 5000), noise(n)) * env(n, .0002, .003)
    return (body + .6 * click) * .7
FORM = {'a': (800, 1150), 'o': (450, 800), 'e': (400, 2000), 'i': (300, 2300), 'u': (325, 700)}
def vox(vowel, f, dur, vib=.25):
    n = int(dur * SR); t = np.arange(n) / SR
    ph = np.cumsum(f * 2 ** (vib * np.sin(2 * np.pi * 5 * t) / 12)) / SR
    src = 2 * (ph % 1) - 1; out = 0
    for fc, g in zip(FORM[vowel], (1.0, .6)):
        out = out + g * signal.sosfilt(bp(fc * .85, fc * 1.15), src)
    return np.tanh(2.2 * out) * env(n, .008, dur * .45) * .5
def neigh(dur=1.0, f0=1050):                  # rzenie konia: wysoki start, szybki tryl, zjazd w dol (kreskowka)
    n = int(dur * SR); t = np.arange(n) / SR
    glide = f0 * (0.42 + .58 * np.exp(-t / (dur * .45)))
    trill = 2 ** (2.6 * np.sin(2 * np.pi * (14 + 6 * t / dur) * t) / 12)
    ph = np.cumsum(glide * trill) / SR
    src = 2 * (ph % 1) - 1
    out = .8 * signal.sosfilt(bp(1700, 2700), src) + .5 * signal.sosfilt(bp(450, 900), src) + .15 * signal.sosfilt(bp(3000, 4200), src)
    trem = .65 + .35 * np.abs(np.sin(2 * np.pi * 7 * t))
    a = np.minimum(1, t / .03) * np.clip(1 - (t / dur) ** 2, 0, 1)
    return np.tanh(2.5 * out) * a * trem * .55
def lead(f, dur, bend=-3.0):
    n = int(dur * SR); t = np.arange(n) / SR
    semi = .45 * np.sin(2 * np.pi * 6.5 * t) + bend * np.clip((t / dur - .6) / .4, 0, 1) ** 2
    out = 0
    for det in (-.12, 0, .13):
        out = out + (2 * ((np.cumsum(f * 2 ** ((semi + det) / 12)) / SR) % 1) - 1)
    out = signal.sosfilt(signal.butter(2, 2600, 'lp', fs=SR, output='sos'), out)
    return np.tanh(1.8 * out / 3) * env(n, .005, dur * .55) * .32
def riser(dur):
    n = int(dur * SR); t = np.arange(n) / SR; x = noise(n); out = np.zeros(n); blk = 1024
    for i in range(0, n, blk):
        fc = 300 * (6000 / 300) ** (i / n)
        out[i:i + blk] = signal.sosfilt(bp(fc * .7, min(fc * 1.4, SR / 2 - 100)), x[i:i + blk])
    return out * (t / dur) ** 2 * .5
def crash():
    n = int(1.2 * SR)
    return signal.sosfilt(signal.butter(2, 5000, 'hp', fs=SR, output='sos'), noise(n)) * env(n, .001, .35) * .35
def boing(dur=.35, f0=180):                   # sprezynka na skok
    n = int(dur * SR); t = np.arange(n) / SR
    f = f0 * (1 + 1.4 * t / dur) * 2 ** (.8 * np.sin(2 * np.pi * 22 * t) / 12)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, .002, dur * .5) * .35

class Mix:
    def __init__(self, dur):
        self.n = int((dur + 1.5) * SR); self.x = np.zeros(self.n); self.dur = dur
    def put(self, s, t, g=1.0):
        i = int(t * SR)
        if i >= self.n or i < 0: return
        j = min(self.n, i + len(s)); self.x[i:j] += s[:j - i] * g
    def save(self, path, drive=1.5):
        import wave
        m = np.tanh(self.x * drive); m = m / (np.abs(m).max() + 1e-9) * .89
        e = int(self.dur * SR); f = int((self.dur - .25) * SR)
        m[f:e] *= np.linspace(1, 0, e - f)
        with wave.open(path, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((m[:e] * 32767).astype(np.int16).tobytes())

# =============================== tla ===============================
hw, hh = W // 2, H // 2
YY, XX = np.mgrid[0:hh, 0:hw].astype(float)
def up(a): return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).resize((W, H), Image.BICUBIC).convert('RGBA')

def rays(t, c1, c2, n=14):
    ang = np.arctan2(YY - hh * .5, XX - hw * .5)
    st = (np.sin(ang * n + t * 2.5) > 0)[..., None]
    r = np.hypot(XX - hw * .5, YY - hh * .5)[..., None] / (hh * .7)
    return up(np.where(st, np.array(c1, float), np.array(c2, float)) * (1 - .35 * r) + 255 * np.clip(1 - r * 2.2, 0, 1) * .6)

def hallway(t, light=(238, 238, 210), dark=(118, 150, 85)):
    hz = hh * .40
    wall = np.array([236, 233, 226.]) - 30 * (np.abs(XX - hw / 2) / hw)[..., None]
    img = wall.copy()
    z = 260.0 / np.maximum(YY - hz, 1)
    chk = ((np.floor((XX - hw / 2) * z / 90) + np.floor(z * 6 + t * 7)) % 2 == 0)[..., None]
    fc = np.where(chk, np.array(light, float), np.array(dark, float))
    fog = np.clip((YY - hz) / (hh - hz), 0, 1)[..., None] ** .5
    img = np.where((YY > hz)[..., None], fc * fog + wall * (1 - fog), img)
    return up(img)

def oil(t):
    x, y = XX[::2, ::2] / 60, YY[::2, ::2] / 60
    for k in range(3):
        x, y = x + .8 * np.sin(y * 1.3 + t * .9 + k), y + .8 * np.sin(x * 1.1 - t * .7 + k * 2)
    h = ((np.sin(x * .9 + np.sin(y * .7)) + np.sin(y * 1.1 + t * .5)) * .18 + t * .08) % 1
    rgb = .55 + .45 * np.stack([.5 + .5 * np.cos(2 * np.pi * (h + o)) for o in (0, .33, .67)], -1)
    return Image.fromarray((rgb * 255).astype(np.uint8)).resize((W, H), Image.BICUBIC).convert('RGBA')

def mosaic(seed, white=0.0):
    r = np.random.default_rng(seed)
    blk = r.uniform(.55, 1, (H // 60 + 1, W // 60 + 1, 3)) * 255 * (1 - white) + 255 * white
    return Image.fromarray(blk.astype(np.uint8)).resize((blk.shape[1] * 60, blk.shape[0] * 60), Image.NEAREST).crop((0, 0, W, H)).convert('RGBA')

TINTS = [(255, 230, 40), (60, 255, 120), (80, 170, 255), (190, 90, 255), (255, 80, 90)]
def tint(img, col, a=.42):
    arr = np.asarray(img.convert('RGB')).astype(float)
    t_ = arr.mean(2, keepdims=True) * np.array(col) / 255 * 1.25
    return Image.fromarray(np.clip(arr * (1 - a) + t_ * a, 0, 255).astype(np.uint8)).convert('RGBA')

# =============================== ruch ===============================
def back(u, s=2.0):
    u = min(max(u, 0.0), 1.0) - 1
    return 1 + (s + 1) * u ** 3 + s * u ** 2
def squash(u):
    e = math.exp(-u * 7) * math.cos(u * 18)
    return 1 + .32 * e, 1 - .26 * e
def place(base, fig, x, y, sx=1.0, sy=1.0, rot=0.0, alpha=1.0, flip=False):
    f = fig.transpose(Image.FLIP_LEFT_RIGHT) if flip else fig
    f = f.resize((max(2, int(f.width * sx)), max(2, int(f.height * sy))), Image.BICUBIC)
    if rot: f = f.rotate(rot, resample=Image.BICUBIC, expand=True)
    if alpha < 1: f.putalpha(f.getchannel('A').point(lambda v: int(v * alpha)))
    base.alpha_composite(f, (int(x - f.width / 2), int(y - f.height / 2)))
def zoom_punch(base, z):
    if z <= 1.002: return base
    bw_, bh_ = int(W * z), int(H * z)
    return base.resize((bw_, bh_), Image.BILINEAR).crop(((bw_ - W) // 2, (bh_ - H) // 2, (bw_ - W) // 2 + W, (bh_ - H) // 2 + H))
