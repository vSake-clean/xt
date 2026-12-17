from PIL import Image, ImageDraw, ImageFont
import sys, textwrap
SRC = sys.argv[1]
im = Image.open(SRC).convert("RGB")
W = im.width
cat = im.crop((0, 885, W, 1575))
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
memy = [
  ("kot_lodowka", "KIEDY KTOŚ W KUCHNI\nOTWIERA LODÓWKĘ", "JA, KTÓRY „PRZYPADKIEM” TU JESTEM"),
  ("kot_klasa", "NAUCZYCIEL: „KTOŚ Z WAS TO ZROBIŁ”\nJA, KTÓRY TO ZROBIŁEM:", ""),
  ("kot_niekoty", "KTOŚ: „NIE LUBIĘ KOTÓW”", "KOT: zapamiętam to."),
  ("kot_klawiatura", "CZEKAM AŻ USIĄDZIESZ\nDO WAŻNEJ PRACY", "…ŻEBYM MÓGŁ POŁOŻYĆ SIĘ NA KLAWIATURZE"),
  ("kot_chipsy", "SŁYSZĘ SZELEST PACZKI CHIPSÓW", "Z DRUGIEGO KOŃCA MIESZKANIA"),
]
def blok(tekst, size=64, maxw=W-80):
    f = ImageFont.truetype(FONT, size)
    linie = []
    for para in tekst.split("\n"):
        slowa, cur = para.split(), ""
        for s in slowa:
            t = (cur + " " + s).strip()
            if f.getlength(t) <= maxw: cur = t
            else: linie.append(cur); cur = s
        linie.append(cur)
    lh = int(size * 1.25)
    img = Image.new("RGB", (W, lh * len(linie) + 50), "white")
    d = ImageDraw.Draw(img)
    for i, l in enumerate(linie):
        d.text(((W - f.getlength(l)) / 2, 25 + i * lh), l, font=f, fill="black")
    return img
for nazwa, gora, dol in memy:
    g = blok(gora)
    d = blok(dol) if dol else Image.new("RGB", (W, 20), "white")
    out = Image.new("RGB", (W, g.height + cat.height + d.height), "white")
    out.paste(g, (0, 0)); out.paste(cat, (0, g.height)); out.paste(d, (0, g.height + cat.height))
    ImageDraw.Draw(out).rectangle([0, 0, W-1, out.height-1], outline="black", width=6)
    out.save(f"{nazwa}.png")
    print(nazwa, out.size)
