#!/usr/bin/env python3
"""Tapeta pozioma z podmienionym logo, renderowana od razu w docelowej rozdzielczości.

Użycie:
    python3 tapeta.py LOGO.png [SZEROKOSC]x[WYSOKOSC] [WYJSCIE.mp4] [--logo-y 0.40]

Dłonie: wycięty poziomy pas z oryginału, powiększony (LANCZOS) i lekko wyostrzony.
Logo: rysowane bezpośrednio w rozdzielczości tapety (ostre krawędzie pixel-artu),
z tym samym płynnym obrotem co w swap_logo.py.
--logo-y: na jakiej wysokości ekranu (0-1) ma być środek logo (domyślnie 0.40,
żeby ikony na dole pulpitu nie zasłaniały dłoni).
"""
import subprocess
import sys

import numpy as np
from PIL import Image, ImageFilter

import swap_logo as S


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    logo_y = 0.40
    if "--logo-y" in sys.argv:
        logo_y = float(sys.argv[sys.argv.index("--logo-y") + 1])
        args = [a for a in args if a != str(sys.argv[sys.argv.index("--logo-y") + 1])]
    if not args:
        print(__doc__)
        sys.exit(1)
    logo_path = args[0]
    tw, th = (int(v) for v in (args[1] if len(args) > 1 else "1366x768").split("x"))
    out = args[2] if len(args) > 2 else f"tapeta_{tw}x{th}.mp4"
    inp = "input.mp4"

    # pas ze źródła o proporcjach ekranu, na pełną szerokość oryginału
    band_h = round(S.W * th / tw)
    k = tw / S.W                                  # skala źródło -> tapeta
    y0 = int(round(S.CY - logo_y * band_h))
    y0 = max(0, min(S.H - band_h, y0))

    print("Pomiar obrotu oryginalnego logo...")
    thetas = S.angles_from_widths(S.measure_widths(inp))

    # logo w skali tapety; rozmiar zaokrąglony tak, by piksel pixel-artu był całkowity
    # rozmiar zaokrąglony do wielokrotności 12 (ośmiorniczka ma 12 "pikseli" szerokości),
    # żeby każdy piksel pixel-artu miał całkowitą liczbę pikseli ekranu = ostre krawędzie
    S.SIZE = max(12, round(S.SIZE * k / 12) * 12)
    S.DEPTH = S.DEPTH * k
    logo4 = S.load_logo(logo_path)
    cx = S.CX * k
    cy = (S.CY - y0) * k

    enc = subprocess.Popen(
        ["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
         "-s", f"{tw}x{th}", "-r", "30", "-i", "-", "-c:v", "libx264", "-crf", "14",
         "-preset", "slow", "-tune", "animation", "-pix_fmt", "yuv420p",
         "-movflags", "+faststart", out], stdin=subprocess.PIPE)
    x0, cy0, x1, cy1 = S.CLEAR
    for i, f in enumerate(S.read_frames(inp)):
        frame = Image.fromarray(f.copy())
        frame.paste((0, 0, 0), (x0, cy0, x1, cy1))
        band = frame.crop((0, y0, S.W, y0 + band_h))
        band = band.filter(ImageFilter.SMOOTH)            # mniej artefaktów kompresji
        band = band.resize((tw, th), Image.LANCZOS)
        band = band.filter(ImageFilter.UnsharpMask(radius=2, percent=90, threshold=2))
        # czarne tło naprawdę czarne (bez szumu po wyostrzeniu)
        a = np.array(band)
        a[a.max(axis=2) < 14] = 0
        band = Image.fromarray(a).convert("RGBA")
        obj = S.render_logo(logo4, thetas[min(i, len(thetas) - 1)])
        obj = obj.resize((obj.width // 4, obj.height // 4), Image.LANCZOS)
        band.alpha_composite(obj, (int(round(cx - obj.width / 2)), int(round(cy - obj.height / 2))))
        enc.stdin.write(band.convert("RGB").tobytes())
    enc.stdin.close()
    enc.wait()
    print("Gotowe:", out)


if __name__ == "__main__":
    main()
