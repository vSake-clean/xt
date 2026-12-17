#!/usr/bin/env python3
"""Podmiana obracającego się (3D, wokół osi pionowej) logo w filmie input.mp4.

Użycie:
    python3 swap_logo.py LOGO.png [WEJSCIE.mp4] [WYJSCIE.mp4] [--color #RRGGBB]

LOGO.png najlepiej z przezroczystym tłem. Jeśli tło jest jednolite (np. białe),
zostanie usunięte automatycznie na podstawie koloru narożnika.

Jak to działa:
1. Dla każdej klatki mierzy szerokość oryginalnego (pomarańczowego) logo.
2. Z szerokości i momentów "na krawędzi" wylicza kąt obrotu.
3. Zamalowuje oryginał na czarno (tło filmu jest idealnie czarne).
4. Rysuje nowe logo jako bryłę: przednia ściana ściśnięta o cos(kąt),
   boczna grubość przesunięta o sin(kąt), tył lustrzany.
"""
import subprocess
import sys

import numpy as np
from PIL import Image, ImageFilter

W, H = 576, 1024
# Środek i rozmiar oryginalnego logo (zmierzone na filmie)
CX, CY = 285.5, 513.5
SIZE = 80          # szerokość/wysokość przedniej ściany oryginału
DEPTH = 18         # grubość bryły (szerokość widoczna "na krawędzi")
# Prostokąt do zamalowania (palce dłoni kończą się na x=203 i zaczynają na x=377)
CLEAR = (222, 458, 350, 570)
MEASURE = (188, 412, 388, 612)


def probe_frames(path):
    out = subprocess.run(
        ["ffprobe", "-v", "error", "-count_frames", "-select_streams", "v:0",
         "-show_entries", "stream=nb_read_frames", "-of", "csv=p=0", path],
        capture_output=True, text=True, check=True).stdout
    return int(out.strip())


def read_frames(path):
    p = subprocess.Popen(["ffmpeg", "-v", "error", "-i", path, "-f", "rawvideo",
                          "-pix_fmt", "rgb24", "-"], stdout=subprocess.PIPE)
    n = W * H * 3
    while True:
        buf = p.stdout.read(n)
        if len(buf) < n:
            break
        yield np.frombuffer(buf, np.uint8).reshape(H, W, 3)
    p.wait()


def measure_widths(path):
    x0, y0, x1, y1 = MEASURE
    widths = []
    for f in read_frames(path):
        c = f[y0:y1, x0:x1].astype(int)
        r, g, b = c[..., 0], c[..., 1], c[..., 2]
        m = (r > 80) & (r - g > 40) & (r - b > 50)
        xs = np.nonzero(m.any(0))[0]
        widths.append(xs.max() - xs.min() + 1 if len(xs) else DEPTH)
    return np.array(widths, float)


def angles_from_widths(w):
    """Kąt obrotu (rad) dla każdej klatki."""
    n = len(w)
    # klatki "na krawędzi" = lokalne minima szerokości
    edges = []
    i = 0
    while i < n:
        if w[i] < 30:
            j = i
            while j < n and w[j] < 30:
                j += 1
            seg = np.arange(i, j)
            edges.append(seg[np.argmin(w[i:j])] if j - i < 3 else
                         seg[w[i:j] == w[i:j].min()].mean())
            i = j
        else:
            i += 1
    edges = np.array(edges, float)
    period = np.mean(np.diff(edges)) if len(edges) > 1 else 75.0
    knots_x = np.concatenate([[edges[0] - period], edges, [edges[-1] + period]])
    knots_y = np.pi / 2 + np.pi * np.arange(-1, len(edges) + 1)
    lin = np.interp(np.arange(n), knots_x, knots_y,
                    left=None, right=None)
    # ekstrapolacja liniowa poza węzłami
    lin = np.where(np.arange(n) < knots_x[0],
                   knots_y[0] + (np.arange(n) - knots_x[0]) * np.pi / period, lin)
    lin = np.where(np.arange(n) > knots_x[-1],
                   knots_y[-1] + (np.arange(n) - knots_x[-1]) * np.pi / period, lin)
    # doprecyzowanie z szerokości: SIZE*|cos| + DEPTH*|sin| = w
    out = []
    grid = np.linspace(0, np.pi / 2, 2001)
    proj = SIZE * np.cos(grid) + DEPTH * np.sin(grid)
    for t, wi in zip(lin, w):
        base = np.round(t / np.pi) * np.pi        # najbliższe "na wprost"
        a = grid[np.argmin(np.abs(proj - wi))]    # odchylenie od "na wprost"
        out.append(base + a * np.sign(t - base))
    return np.array(out)


def load_logo(path, color=None):
    im = Image.open(path).convert("RGBA")
    a = np.array(im).astype(float)
    if a[..., 3].min() > 250:  # brak przezroczystości -> usuń tło po kolorze narożnika
        bg = a[0, 0, :3]
        dist = np.abs(a[..., :3] - bg).max(axis=2)
        a[..., 3] = np.clip((dist - 20) * 6, 0, 255)
    if color:
        rgb = np.array([int(color[i:i + 2], 16) for i in (1, 3, 5)], float)
        a[..., :3] = rgb
    im = Image.fromarray(a.astype(np.uint8), "RGBA")
    im = im.crop(im.getbbox())
    s = SIZE / max(im.size)
    big = Image.new("RGBA", (round(im.width * s * 4), round(im.height * s * 4)))
    return im.resize(big.size, Image.LANCZOS)  # 4x nadpróbkowanie


def shade(img, k):
    a = np.array(img).astype(float)
    a[..., :3] *= k
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA")


def squeeze(img, fw):
    """Ściska obraz w poziomie do szerokości fw, nie gubiąc krycia przy bardzo wąskich klatkach."""
    face = img.resize((fw, img.height), Image.LANCZOS)
    if fw >= img.width // 3:
        return face
    a = np.array(img)[..., 3]
    bins = np.linspace(0, img.width, fw + 1).astype(int)[:-1]
    amax = np.maximum.reduceat(a, bins, axis=1)
    rgb = np.array(img.resize((fw, img.height), Image.BOX))
    # kolor bez "rozbielenia" przez przezroczyste piksele
    prem = np.array(img).astype(float)
    w = prem[..., 3:4] / 255.0
    num = np.add.reduceat(prem[..., :3] * w, bins, axis=1)
    den = np.add.reduceat(w, bins, axis=1)
    rgb[..., :3] = np.clip(num / np.maximum(den, 1e-6), 0, 255).astype(np.uint8)
    rgb[..., 3] = amax
    return Image.fromarray(rgb, "RGBA")


_RIM = {}


def rim_color(img):
    """Średni kolor pikseli na obrysie logo (z tego koloru jest ściana boczna)."""
    if id(img) not in _RIM:
        a = np.array(img)
        solid = a[..., 3] > 128
        inner = np.array(Image.fromarray((solid * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(9))) > 0
        rim = solid & ~inner
        _RIM[id(img)] = a[..., :3][rim].mean(0).astype(np.uint8)
    return _RIM[id(img)]


def render_logo(logo4, theta):
    """Zwraca obraz RGBA (4x) z bryłą logo dla kąta theta.

    Model: płaska bryła o grubości DEPTH obracana wokół osi Y.
    Warstwa na głębokości z jest ściśnięta o cos(theta) i przesunięta o z*sin(theta).
    """
    S = 4
    c, s = np.cos(theta), np.sin(theta)
    canvas = Image.new("RGBA", (int((SIZE + DEPTH) * S * 1.5), int(SIZE * S * 1.4)))
    ox, oy = canvas.width / 2, canvas.height / 2
    fw = max(2, int(round(logo4.width * abs(c))))
    face = squeeze(logo4, fw)
    if c < 0:
        face = face.transpose(Image.FLIP_LEFT_RIGHT)   # tył jest lustrzany
    # ściana boczna: kolor obrysu logo, przyciemniony
    fa = np.array(face)
    fa[..., :3] = rim_color(logo4)
    side = shade(Image.fromarray(fa, "RGBA"), 0.5 + 0.15 * abs(s))
    steps = max(2, int(DEPTH * S))
    zs = np.linspace(-DEPTH / 2, DEPTH / 2, steps)
    if c < 0:
        zs = zs[::-1]          # bliżej widza jest tylna ściana
    for k, z in enumerate(zs):
        layer = side if k < steps - 1 else shade(face, 0.8 + 0.2 * abs(c))
        x = ox - fw / 2 + z * s * S
        canvas.alpha_composite(layer, (int(round(x)), int(round(oy - face.height / 2))))
    return canvas


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    color = None
    if "--color" in sys.argv:
        color = sys.argv[sys.argv.index("--color") + 1]
        args = [a for a in args if a != color]
    if not args:
        print(__doc__)
        sys.exit(1)
    logo_path = args[0]
    inp = args[1] if len(args) > 1 else "input.mp4"
    out = args[2] if len(args) > 2 else "output.mp4"

    logo4 = load_logo(logo_path, color)
    print("Pomiar obrotu oryginalnego logo...")
    thetas = angles_from_widths(measure_widths(inp))

    enc = subprocess.Popen(
        ["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
         "-s", f"{W}x{H}", "-r", "30", "-i", "-", "-i", inp,
         "-map", "0:v", "-map", "1:a?", "-c:v", "libx264", "-crf", "16",
         "-preset", "slow", "-pix_fmt", "yuv420p", "-c:a", "copy",
         "-movflags", "+faststart", out], stdin=subprocess.PIPE)
    x0, y0, x1, y1 = CLEAR
    for i, f in enumerate(read_frames(inp)):
        frame = Image.fromarray(f.copy())
        frame.paste((0, 0, 0), (x0, y0, x1, y1))
        obj = render_logo(logo4, thetas[min(i, len(thetas) - 1)])
        obj = obj.resize((obj.width // 4, obj.height // 4), Image.LANCZOS)
        frame = frame.convert("RGBA")
        frame.alpha_composite(obj, (int(round(CX - obj.width / 2)), int(round(CY - obj.height / 2))))
        enc.stdin.write(frame.convert("RGB").tobytes())
    enc.stdin.close()
    enc.wait()
    print("Gotowe:", out)


if __name__ == "__main__":
    main()
