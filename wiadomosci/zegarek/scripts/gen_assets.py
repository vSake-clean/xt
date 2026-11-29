#!/usr/bin/env python3
"""Grafiki aplikacji Wiadomości na Redmi Watch 4.

Zegarek nie rysuje tekstu w szybkich aplikacjach, więc wiadomości są
składane z obrazków pojedynczych znaków. Są trzy zestawy:
  b_<hex>.png  pogrubiony, biały   (nadawca)
  r_<hex>.png  zwykły, biały       (treść)
  s_<hex>.png  mały, szary         (aplikacja, godzina, numer strony)
Szerokość każdego znaku trafia do src/common/glyphs.js, dzięki czemu
tekst ma normalne (proporcjonalne) odstępy i da się go zawijać.

Do tego ikony komunikatorów (kółko z literą, bez logotypów), przyciski
i napisy stałe. Czcionka: DejaVu Sans.

Uruchom:  python3 scripts/gen_assets.py
"""

import json
import math
import os

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
COMMON = os.path.join(ROOT, "src", "common")
IMG = os.path.join(COMMON, "img")
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
SS = 4

# Znaki, które umie pokazać zegarek. Resztę zamienia src/common/text.js.
CHARSET = ("".join(chr(c) for c in range(32, 127)) +
           "ĄĆĘŁŃÓŚŹŻąćęłńóśźż" + "„”’‘–—…€°«»·•")

# zestaw: (czcionka, rozmiar, wysokość komórki, linia bazowa, kolor)
SETS = {
    "b": (FONT_BOLD, 21, 28, 21, (255, 255, 255, 255)),
    "r": (FONT, 20, 28, 21, (232, 232, 236, 255)),
    "s": (FONT, 15, 20, 15, (150, 150, 158, 255)),
}

# ikony aplikacji: id -> (kolor tła, litera, kolor litery)
BADGES = {
    "wa": ((37, 211, 102), "W", (255, 255, 255)),
    "ms": ((0, 132, 255), "M", (255, 255, 255)),
    "tg": ((42, 171, 238), "T", (255, 255, 255)),
    "ig": ((225, 48, 108), "I", (255, 255, 255)),
    "sc": ((255, 252, 0), "S", (0, 0, 0)),
    "dc": ((88, 101, 242), "D", (255, 255, 255)),
    "sg": ((58, 118, 240), "S", (255, 255, 255)),
    "sms": ((52, 199, 89), "✉", (255, 255, 255)),
    "app": ((99, 99, 102), "•", (255, 255, 255)),
}

WHITE = (255, 255, 255, 255)
GRAY = (150, 150, 158, 255)
ACCENT = (76, 175, 255, 255)


def save(img, name, allow_blank=False):
    path = os.path.join(COMMON if name == "logo.png" else IMG, name)
    img.save(path, optimize=True)
    if not allow_blank:
        assert Image.open(path).getbbox() is not None, "pusty obrazek: " + name


def glyph_sets():
    widths = {}
    for key, (path, size, h, base, color) in SETS.items():
        f = ImageFont.truetype(path, size * SS)
        table = {}
        for ch in CHARSET:
            w = max(1, int(math.ceil(f.getlength(ch) / SS)))
            img = Image.new("RGBA", (w * SS, h * SS), (0, 0, 0, 0))
            if ch != " ":
                ImageDraw.Draw(img).text((0, base * SS), ch, font=f, fill=color, anchor="ls")
            name = "%s_%x.png" % (key, ord(ch))
            save(img.resize((w, h), Image.LANCZOS), name, allow_blank=(ch == " "))
            table[ch] = w
        widths[key] = {"h": h, "w": table}
    with open(os.path.join(COMMON, "glyphs.js"), "w") as out:
        out.write("// Wygenerowane przez scripts/gen_assets.py: szerokości znaków w pikselach.\n")
        out.write("export const GLYPHS = " + json.dumps(widths, ensure_ascii=False) + "\n")
    return widths


def badge(key, bg, letter, fg, n=40):
    N = n * SS
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([0, 0, N - 1, N - 1], fill=bg + (255,))
    f = ImageFont.truetype(FONT_BOLD if letter.isalpha() else FONT, int(N * 0.5))
    d.text((N / 2, N / 2 + N * 0.02), letter, font=f, fill=fg + (255,), anchor="mm")
    save(img.resize((n, n), Image.LANCZOS), "a_%s.png" % key)


def text_img(name, s, box, size, color=WHITE, bold=False):
    w, h = box[0] * SS, box[1] * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    f = ImageFont.truetype(FONT_BOLD if bold else FONT, size * SS)
    ImageDraw.Draw(img).text((w / 2, h / 2), s, font=f, fill=color, anchor="mm")
    save(img.resize(box, Image.LANCZOS), name)


def arrow(name, direction, box=(40, 34), color=WHITE):
    w, h = box[0] * SS, box[1] * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx, cy, r = w / 2, h / 2, h * 0.28
    pts = {
        "left": [(cx + r * 0.5, cy - r), (cx - r * 0.5, cy), (cx + r * 0.5, cy + r)],
        "right": [(cx - r * 0.5, cy - r), (cx + r * 0.5, cy), (cx - r * 0.5, cy + r)],
        "up": [(cx - r, cy + r * 0.5), (cx, cy - r * 0.5), (cx + r, cy + r * 0.5)],
        "down": [(cx - r, cy - r * 0.5), (cx, cy + r * 0.5), (cx + r, cy - r * 0.5)],
    }[direction]
    d.line(pts, fill=color, width=int(3.2 * SS), joint="curve")
    for p in (pts[0], pts[2]):
        rr = 1.6 * SS
        d.ellipse([p[0] - rr, p[1] - rr, p[0] + rr, p[1] + rr], fill=color)
    save(img.resize(box, Image.LANCZOS), name)


def trash(name, box=(40, 34), armed=False):
    """Kosz; uzbrojony (po pierwszym dotknięciu) jest biały na czerwonym kółku."""
    w, h = box[0] * SS, box[1] * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (255, 105, 97, 255)
    if armed:
        d.ellipse([w / 2 - h / 2, 0, w / 2 + h / 2, h - 1], fill=c)
        c = WHITE
    d.rectangle([w * 0.32, h * 0.32, w * 0.68, h * 0.86], outline=c, width=int(2.6 * SS))
    d.line([(w * 0.24, h * 0.27), (w * 0.76, h * 0.27)], fill=c, width=int(2.8 * SS))
    d.line([(w * 0.42, h * 0.18), (w * 0.58, h * 0.18)], fill=c, width=int(2.6 * SS))
    for x in (0.44, 0.56):
        d.line([(w * x, h * 0.42), (w * x, h * 0.76)], fill=c, width=int(1.8 * SS))
    save(img.resize(box, Image.LANCZOS), name)


def logo():
    n = 96 * SS
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([0, 0, n - 1, n - 1], fill=(28, 110, 200, 255))
    # dymek rozmowy
    d.rounded_rectangle([n * 0.2, n * 0.24, n * 0.8, n * 0.66], radius=n * 0.12, fill=WHITE)
    d.polygon([(n * 0.3, n * 0.6), (n * 0.28, n * 0.8), (n * 0.46, n * 0.64)], fill=WHITE)
    for i, x in enumerate((0.36, 0.5, 0.64)):
        r = n * 0.045
        d.ellipse([n * x - r, n * 0.45 - r, n * x + r, n * 0.45 + r], fill=(28, 110, 200, 255))
    save(img.resize((96, 96), Image.LANCZOS), "logo.png")


def main():
    os.makedirs(IMG, exist_ok=True)
    for f in os.listdir(IMG):
        if f.endswith(".png"):
            os.remove(os.path.join(IMG, f))
    glyph_sets()
    for key, (bg, letter, fg) in BADGES.items():
        badge(key, bg, letter, fg)
    text_img("t_title.png", "Wiadomości", (230, 40), 26, ACCENT, bold=True)
    text_img("t_empty.png", "Brak wiadomości", (330, 34), 22)
    text_img("t_empty2.png", "Nowe wiadomości z telefonu", (330, 26), 16, GRAY)
    text_img("t_empty3.png", "pojawią się tutaj", (330, 26), 16, GRAY)
    arrow("i_back.png", "left")
    arrow("i_prev.png", "left")
    arrow("i_next.png", "right")
    arrow("i_up.png", "up")
    arrow("i_down.png", "down")
    trash("i_trash.png")
    trash("i_trash2.png", armed=True)
    logo()
    print("OK:", len(os.listdir(IMG)), "obrazków w src/common/img")


if __name__ == "__main__":
    main()
