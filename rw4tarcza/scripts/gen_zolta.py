#!/usr/bin/env python3
"""Tarcza "Żółta" dla Redmi Watch 4 (390x450), po polsku.

Duża godzina (godziny białe, minuty w kolorze akcentu) z poświatą, dzień
tygodnia (zmienia się sam: 7 obrazków, źródło 2012), data, bateria i sześć
kafelków z ikoną, nazwą i jednostką: kroki, kalorie, tętno, sen (ocena),
stres i tlen we krwi.

  python3 scripts/gen_zolta.py [kolor]          # kolor: zolty (domyślny),
                                                # pomaranczowy, niebieski,
                                                # zielony, czerwony, bialy
  python3 scripts/gen_zolta.py --warianty X.png # podgląd wszystkich kolorów
  python3 scripts/gen_zolta.py --dni X.png      # podgląd 7 dni tygodnia

Bezpieczeństwo: tarcza używa tylko tych samych typów elementów co "Nocna",
która działa na zegarku: obrazek (Shape 30), lista dnia tygodnia (Shape 31,
źródło 2012) i liczby (Shape 32). Ikony, nazwy, jednostki i kafelki są
narysowane w obrazku tła, więc nie dokładają widgetów. Liczby statystyk mają
11 obrazków (0-9 i "-" na brak pomiaru), tak jak oficjalne tarcze RW4/RW5.
Źródła danych są z listy obsługiwanej przez Redmi Watch 4 (device-info.json
w Watchface Designer). Nie ma pierścieni postępu, wskazówek ani dużych list
obrazków (Pierścień miał 21 obrazków 320x320 i zawieszał zegarek).

Czcionka Rubik (licencja SIL OFL, pobierana do build/fonts/):
  https://github.com/google/fonts/tree/main/ofl/rubik

Wynik: build/zolta.json + podglad-zolta.png. Kompilacja:
  node scripts/build.mjs <watchface-designer> Zolta.bin build/zolta.json
"""

import base64
import json
import math
import os
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BUILD = os.path.join(ROOT, "build")
IMG = os.path.join(BUILD, "img_zolta")
FONTS = os.path.join(BUILD, "fonts")
FONT_URLS = {
    "Rubik[wght].ttf": "https://raw.githubusercontent.com/google/fonts/main/ofl/rubik/Rubik%5Bwght%5D.ttf",
}
W, H, SS = 390, 450, 4
RUBIK = "Rubik[wght].ttf"

WHITE = (246, 246, 246, 255)
DIM = (140, 140, 145, 255)
CARD = (22, 22, 24, 255)
# kolor akcentu: minuty, dzień tygodnia, ikony, nazwy statystyk, ramki kafelków
SCHEMES = {
    "zolty": (250, 224, 32, 255),
    "pomaranczowy": (255, 149, 0, 255),
    "niebieski": (90, 200, 250, 255),
    "zielony": (60, 210, 100, 255),
    "czerwony": (255, 69, 58, 255),
    "bialy": (170, 170, 175, 255),
}
ACCENT = SCHEMES["zolty"]

BIG = (76, 108)        # cyfry godziny
TOP = (15, 24)         # cyfry daty i baterii
STAT = (19, 30)        # cyfry w kafelkach
DAYS = ["Niedziela", "Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota"]
# długość przykładowej wartości w packerze (do wyśrodkowania liczb);
# źródła spoza jego tabeli dostają domyślnie 6 znaków
DEMO_LEN = {"0821": 5, "0823": 5, "0822": 3, "0826": 2, "0841": 3, "1028": 6, "0825": 6}

# kafelki: (źródło, ile cyfr, nazwa, jednostka, ikona)
STATS = [
    ("0821", 5, "Kroki", "dzisiaj", "steps"),
    ("0823", 4, "Kalorie", "kcal", "flame"),
    ("0822", 3, "Tętno", "bpm", "heart"),
    ("1028", 3, "Sen", "ocena /100", "moon"),
    ("0826", 3, "Stres", "/100", "stress"),
    ("0825", 3, "Tlen", "SpO₂ %", "drop"),
]
COLS = (22, 140, 258)
ROWS = (226, 326)
CARD_W, CARD_H = 110, 90

images = {}


# ---------------------------------------------------------------- narzędzia
def fonts():
    os.makedirs(FONTS, exist_ok=True)
    for name, url in FONT_URLS.items():
        path = os.path.join(FONTS, name)
        if not os.path.exists(path):
            subprocess.run(["curl", "-sSL", "-f", "-o", path, url], check=True)


def font(size, style, name=RUBIK):
    f = ImageFont.truetype(os.path.join(FONTS, name), size)
    f.set_variation_by_name(style)
    return f


def add(name, img):
    img = img.convert("RGBA")
    img.save(os.path.join(IMG, name))
    images[name] = {"width": img.width, "height": img.height,
                    "rgba": base64.b64encode(img.tobytes()).decode("ascii")}


def cell(name, text, box, fnt, color):
    w, h = box[0] * SS, box[1] * SS
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(img).text((w / 2, h / 2), text, font=fnt, fill=color, anchor="mm")
    add(name, img.resize(box, Image.LANCZOS))


def digits(prefix, box, fnt, color, dash=False):
    names = []
    for i, ch in enumerate("0123456789" + ("-" if dash else "")):
        nm = "%s_%s.png" % (prefix, "minus" if ch == "-" else ch)
        cell(nm, ch, box, fnt, color)
        names.append(nm)
    return names


def fit(style, text, max_w, max_h, start):
    """Największy rozmiar czcionki, przy którym tekst mieści się w polu."""
    size = start
    while size > 8:
        f = font(size * SS, style)
        l, t, r, b = f.getbbox(text)
        if r - l <= max_w * SS and b - t <= max_h * SS:
            return f
        size -= 1
    return font(8 * SS, style)


# ---------------------------------------------------------------- ikony (rysowane w skali SS)
def icon(d, kind, x, y, s, c):
    """Prosta ikona o rozmiarze s (już w skali SS) w punkcie (x, y)."""
    if kind == "steps":
        for ox, oy in ((0.08, 0.32), (0.52, 0.06)):
            d.ellipse([x + s * ox, y + s * oy, x + s * (ox + 0.32), y + s * (oy + 0.48)], fill=c)
            d.ellipse([x + s * (ox + 0.07), y + s * (oy + 0.52), x + s * (ox + 0.25), y + s * (oy + 0.68)], fill=c)
    elif kind == "flame":
        outer = [(0.5, 0.0), (0.66, 0.2), (0.84, 0.42), (0.88, 0.64), (0.78, 0.86), (0.5, 0.98),
                 (0.22, 0.86), (0.12, 0.64), (0.2, 0.4), (0.34, 0.52), (0.38, 0.26)]
        inner = [(0.5, 0.5), (0.62, 0.68), (0.62, 0.84), (0.5, 0.92), (0.38, 0.84), (0.38, 0.68)]
        d.polygon([(x + s * a, y + s * b) for a, b in outer], fill=c)
        d.polygon([(x + s * a, y + s * b) for a, b in inner], fill=CARD)
    elif kind == "heart":
        r = s * 0.24
        d.ellipse([x + s * 0.04, y + s * 0.12, x + s * 0.04 + 2 * r, y + s * 0.12 + 2 * r], fill=c)
        d.ellipse([x + s * 0.96 - 2 * r, y + s * 0.12, x + s * 0.96, y + s * 0.12 + 2 * r], fill=c)
        d.polygon([(x + s * 0.06, y + s * 0.42), (x + s * 0.94, y + s * 0.42), (x + s * 0.5, y + s * 0.92)], fill=c)
    elif kind == "moon":
        d.ellipse([x + s * 0.06, y + s * 0.06, x + s * 0.94, y + s * 0.94], fill=c)
        d.ellipse([x + s * 0.36, y - s * 0.08, x + s * 1.1, y + s * 0.66], fill=CARD)
        # "z" obok księżyca
        d.text((x + s * 0.86, y + s * 0.18), "z", font=font(int(s * 0.42), "Bold"), fill=c, anchor="mm")
    elif kind == "stress":
        # wykres "puls" w kółku
        d.ellipse([x + s * 0.04, y + s * 0.04, x + s * 0.96, y + s * 0.96], outline=c, width=int(s * 0.09))
        d.line([(x + s * 0.2, y + s * 0.55), (x + s * 0.38, y + s * 0.55), (x + s * 0.48, y + s * 0.3),
                (x + s * 0.58, y + s * 0.72), (x + s * 0.66, y + s * 0.5), (x + s * 0.8, y + s * 0.5)],
               fill=c, width=int(s * 0.08), joint="curve")
    elif kind == "drop":
        d.polygon([(x + s * 0.5, y + s * 0.04), (x + s * 0.2, y + s * 0.55), (x + s * 0.8, y + s * 0.55)], fill=c)
        d.ellipse([x + s * 0.18, y + s * 0.34, x + s * 0.82, y + s * 0.96], fill=c)
    elif kind == "calendar":
        d.rounded_rectangle([x + s * 0.06, y + s * 0.14, x + s * 0.94, y + s * 0.94], radius=s * 0.12,
                            outline=c, width=int(s * 0.09))
        d.rectangle([x + s * 0.06, y + s * 0.14, x + s * 0.94, y + s * 0.36], fill=c)
        for px in (0.3, 0.7):
            d.line([(x + s * px, y), (x + s * px, y + s * 0.24)], fill=c, width=int(s * 0.1))
    elif kind == "battery":
        d.rounded_rectangle([x + s * 0.04, y + s * 0.24, x + s * 0.84, y + s * 0.76], radius=s * 0.1,
                            outline=WHITE, width=int(s * 0.08))
        d.rectangle([x + s * 0.86, y + s * 0.4, x + s * 0.96, y + s * 0.6], fill=WHITE)
        d.polygon([(x + s * 0.5, y + s * 0.3), (x + s * 0.3, y + s * 0.53), (x + s * 0.45, y + s * 0.53),
                   (x + s * 0.38, y + s * 0.72), (x + s * 0.6, y + s * 0.46), (x + s * 0.46, y + s * 0.46)], fill=c)


def background():
    """Tło z poświatą za godziną, kafelkami, ikonami, nazwami i jednostkami."""
    big = Image.new("RGBA", (W * SS, H * SS), (0, 0, 0, 255))
    # poświata w kolorze akcentu za minutami
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([150, 100, 380, 220], fill=ACCENT[:3] + (70,))
    gd.ellipse([20, 110, 220, 210], fill=(255, 255, 255, 22))
    glow = glow.filter(ImageFilter.GaussianBlur(34)).resize((W * SS, H * SS), Image.BICUBIC)
    big.alpha_composite(glow)
    d = ImageDraw.Draw(big)
    # górny pasek: kalendarz i bateria
    icon(d, "calendar", 50 * SS, 22 * SS, 22 * SS, ACCENT)
    icon(d, "battery", 262 * SS, 21 * SS, 26 * SS, ACCENT)
    d.text((337 * SS, 34 * SS), "%", font=font(16 * SS, "Medium"), fill=DIM, anchor="lm")
    # kafelki
    border = ACCENT[:3] + (90,)
    lab = font(16 * SS, "SemiBold")
    unit = font(13 * SS, "Regular")
    for i, (src, n, name, un, ic) in enumerate(STATS):
        x, y = COLS[i % 3], ROWS[i // 3]
        d.rounded_rectangle([x * SS, y * SS, (x + CARD_W) * SS, (y + CARD_H) * SS], radius=18 * SS,
                            fill=CARD, outline=border, width=int(1.5 * SS))
        icon(d, ic, (x + 10) * SS, (y + 9) * SS, 20 * SS, ACCENT)
        d.text(((x + 36) * SS, (y + 19) * SS), name, font=lab, fill=ACCENT, anchor="lm")
        d.text(((x + CARD_W / 2) * SS, (y + 78) * SS), un, font=unit, fill=DIM, anchor="mm")
    add("bg.png", big.resize((W, H), Image.LANCZOS))


# ---------------------------------------------------------------- widgety
def num(name, src, x, y, lst, box, n=1, align=0, blank=0):
    return {"Shape": 32, "Name": name, "X": x, "Y": y, "Width": box[0], "Height": box[1],
            "Alpha": 255, "Digits": n, "Alignment": align, "Spacing": 0, "Blanking": blank,
            "DataSrcValue": src, "BitmapList": "|".join(lst)}


def centered(name, src, cx, y, lst, box, n_max):
    # wyśrodkowana liczba, tak samo jak w "Nocnej" (Alignment=1, bez zer z przodu)
    maxlen = min(n_max, DEMO_LEN[src])
    w = num(name, src, cx - box[0] * maxlen // 2, y, lst, box, n_max, 1, 1)
    w["_cx"] = cx
    return w


def image(name, bmp, x, y):
    im = images[bmp]
    return {"Shape": 30, "Name": name, "X": x, "Y": y, "Width": im["width"], "Height": im["height"],
            "Alpha": 255, "Bitmap": bmp}


def preview(widgets, sample):
    canvas = Image.new("RGBA", (W, H))

    def img_of(n):
        im = images[n]
        return Image.frombytes("RGBA", (im["width"], im["height"]), base64.b64decode(im["rgba"]))
    for w in widgets:
        if w["Shape"] == 30:
            canvas.alpha_composite(img_of(w["Bitmap"]), (w["X"], w["Y"]))
        elif w["Shape"] == 31:
            canvas.alpha_composite(img_of(w["BitmapList"].split("|")[sample[w["DataSrcIndex"]]]), (w["X"], w["Y"]))
        elif w["Shape"] == 32:
            names = w["BitmapList"].split("|")
            s = str(sample[w["DataSrcValue"]])
            if w["Digits"] == 1:
                s = s[-1]
            x = w["_cx"] - len(s) * w["Width"] // 2 if "_cx" in w else w["X"]
            for i, ch in enumerate(s):
                canvas.alpha_composite(img_of(names[10 if ch == "-" else int(ch)]), (x + i * w["Width"], w["Y"]))
    # zaokrąglone rogi ekranu (promień 80 jak w Redmi Watch 4)
    mask = Image.new("L", (W * SS, H * SS), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W * SS - 1, H * SS - 1], radius=80 * SS, fill=255)
    out = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    out.paste(canvas, (0, 0), mask.resize((W, H), Image.LANCZOS))
    return out


SAMPLE = {"1001912": 2, "1912": 9, "1212": 1, "1112": 1, "0841": 67, "2012": 6,
          "1000911": 2, "0911": 1, "1211": 0, "1111": 3,
          "0821": 1392, "0823": 382, "0822": 72, "1028": 81, "0826": 28, "0825": 97}


def build(scheme):
    """Rysuje wszystkie obrazki w danym kolorze i zwraca listę widgetów."""
    global ACCENT
    ACCENT = SCHEMES[scheme]
    fonts()
    images.clear()
    os.makedirs(IMG, exist_ok=True)
    for f in os.listdir(IMG):
        os.remove(os.path.join(IMG, f))

    background()
    big = fit("Black", "0", BIG[0] - 4, BIG[1] - 6, 140)
    hour = digits("h", BIG, big, WHITE)
    minute = digits("m", BIG, big, ACCENT)
    top = digits("t", TOP, font(20 * SS, "Medium"), WHITE)
    stat = digits("s", STAT, font(26 * SS, "Medium"), WHITE, dash=True)
    cell("dot.png", ".", (8, TOP[1]), font(20 * SS, "Medium"), WHITE)
    wd = []
    for i, t in enumerate(DAYS):
        nm = "wd_%d.png" % i
        cell(nm, t, (300, 40), fit("Bold", t, 280, 32, 32), ACCENT)
        wd.append(nm)

    ty, gap = 104, 14
    x0 = (W - 4 * BIG[0] - gap) // 2
    widgets = [
        image("bg", "bg.png", 0, 0),
        # data "29.11" obok ikony kalendarza
        num("day_h", "1001912", 80, 21, top, TOP),
        num("day_l", "1912", 95, 21, top, TOP),
        image("dot", "dot.png", 110, 21),
        num("mon_h", "1212", 118, 21, top, TOP),
        num("mon_l", "1112", 133, 21, top, TOP),
        # bateria: liczba między ikoną a znakiem %
        centered("batt", "0841", 313, 21, top, TOP, 3),
        # dzień tygodnia: zegarek sam wybiera jeden z 7 obrazków (0 = niedziela)
        {"Shape": 31, "Name": "weekday", "X": (W - 300) // 2, "Y": 58, "Width": 300, "Height": 40,
         "Alpha": 255, "DataSrcIndex": "2012", "DefaultIndex": 0, "BitmapList": "|".join(wd)},
        # duża godzina: HH białe, MM w kolorze akcentu
        num("hour_h", "1000911", x0, ty, hour, BIG),
        num("hour_l", "0911", x0 + BIG[0], ty, hour, BIG),
        num("min_h", "1211", x0 + 2 * BIG[0] + gap, ty, minute, BIG),
        num("min_l", "1111", x0 + 3 * BIG[0] + gap, ty, minute, BIG),
    ]
    # liczby w kafelkach
    for i, (src, n, name, un, ic) in enumerate(STATS):
        x, y = COLS[i % 3], ROWS[i // 3]
        widgets.append(centered("stat_" + src, src, x + CARD_W // 2, y + 36, stat, STAT, n))
    return widgets


def sheet(panels, cols, path):
    w, h = panels[0].size
    out = Image.new("RGB", (cols * (w + 12) + 12, ((len(panels) + cols - 1) // cols) * (h + 12) + 12), (60, 60, 60))
    for i, p in enumerate(panels):
        out.paste(p.convert("RGB"), (12 + (i % cols) * (w + 12), 12 + (i // cols) * (h + 12)))
    out.save(path)


def main(scheme="zolty"):
    widgets = build(scheme)
    pv = preview(widgets, SAMPLE)
    pv.convert("RGB").save(os.path.join(ROOT, "podglad-zolta.png"))
    small_pv = pv.resize((234, 270), Image.LANCZOS).convert("RGBA")
    face = {
        "deviceType": 365, "title": "Zolta", "faceId": "167210091",
        "widgets": [{k: v for k, v in w.items() if not k.startswith("_")} for w in widgets],
        "images": images,
        "preview": {"width": small_pv.width, "height": small_pv.height,
                    "rgba": base64.b64encode(small_pv.tobytes()).decode("ascii")},
    }
    with open(os.path.join(BUILD, "zolta.json"), "w") as f:
        json.dump(face, f)
    mem = sum(im["width"] * im["height"] * 4 for im in images.values())
    print("OK (%s):" % scheme, len(images), "obrazków,", len(widgets), "widgetów, pamięć obrazków ok.",
          mem // 1024, "KB")


if __name__ == "__main__":
    args = sys.argv[1:]
    if args[:1] == ["--warianty"]:
        sheet([preview(build(k), SAMPLE) for k in SCHEMES], 3, args[1])
    elif args[:1] == ["--dni"]:
        widgets = build(args[2] if len(args) > 2 else "zolty")
        # poniedziałek ... niedziela
        sheet([preview(widgets, dict(SAMPLE, **{"2012": d % 7})) for d in range(1, 8)], 4, args[1])
    else:
        main(args[0] if args else "zolty")
