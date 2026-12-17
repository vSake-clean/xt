# Film MP4: kot macha ogonem od lewa do prawa, w pętli
import sys, math, subprocess
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

SRC = sys.argv[1] if len(sys.argv) > 1 else "kot_oryginal.jpg"
OUT = sys.argv[2] if len(sys.argv) > 2 else "kot_ogon.mp4"
PADX, PADT, PADB = 60, 200, 60          # miejsce na ogon nad i obok kota
SEAM = 872                              # na prawo od tej kolumny jest tylko stary ogon

src = Image.open(SRC).convert("L").crop((0, 885, 1080, 1575))
k = np.asarray(src, np.float32)
k = np.clip((k - 60) * 255 / (190 - 60), 0, 255)
k[:, SEAM:] = 255                        # usuń stary ogon
# usuń początek starego ogona (górna linia odchodząca od kolców)
yy, xx = np.mgrid[0:k.shape[0], 0:k.shape[1]]
def edge_x(y):                          # prawa krawędź kolców: (875,427)->(805,477)->(867,540)
    return np.where(y < 477, 875 + (805 - 875) * (y - 427) / 50, 805 + (867 - 805) * (y - 477) / 63)
stub = (yy > 425) & (yy < 530) & (xx > edge_x(yy) + 14) & (xx < SEAM)
k[stub] = 255

H0, W0 = k.shape
W, H = W0 + 2 * PADX + 120, H0 + PADT + PADB
W += W % 2; H += H % 2
kot = np.full((H, W), 255, np.float32)
kot[PADT:PADT + H0, PADX:PADX + W0] = k

# maska ciała kota: wszystko, czego nie da się zalać od zewnątrz
b = Image.fromarray(np.where(kot < 128, 0, 255).astype(np.uint8)).copy()
ImageDraw.floodfill(b, (0, 0), 128)
cialo = np.asarray(b) != 128
cialo = np.asarray(Image.fromarray((cialo * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(5))) > 0

PX, PY = 842 + PADX, 512 + PADT          # nasada ogona (schowana za kolcami)
L, N = 360, 140                          # długość ogona, liczba punktów
LINIA = 12
S = 2                                    # supersampling

def ogon(t):
    """Zwraca (warstwa ogona, alfa) dla fazy t w [0,1)."""
    img = Image.new("L", (W * S, H * S), 255)
    alfa = Image.new("L", (W * S, H * S), 0)
    di, da = ImageDraw.Draw(img), ImageDraw.Draw(alfa)
    pts, x, y = [], PX, PY
    for i in range(N + 1):
        s = i / N
        # kąt nasady: 92° (pionowo w górę, końcówka nad głową) <-> -6° (płasko w prawo), z opóźnieniem końcówki jak bicz
        kat = 43 + 49 * math.sin(2 * math.pi * (t - 0.14 * s)) + 32 * s ** 2.2
        a = math.radians(kat)
        pts.append((x, y, s))
        x += math.cos(a) * L / N; y -= math.sin(a) * L / N
    for warstwa, extra, kol in ((di, LINIA / 2, 0), (di, -LINIA / 2, 255)):
        for (x, y, s) in pts:
            r = (30 + 10 * s ** 3 + extra) * S
            warstwa.ellipse((x * S - r, y * S - r, x * S + r, y * S + r), fill=kol)
            if kol == 0:
                da.ellipse((x * S - r, y * S - r, x * S + r, y * S + r), fill=255)
    img = np.asarray(img.resize((W, H), Image.LANCZOS), np.float32)
    alfa = np.asarray(alfa.resize((W, H), Image.LANCZOS), np.float32) / 255
    alfa[551 + PADT:, :] = 0               # ogon leży na linii podłogi, nie pod nią
    return img, alfa

FPS, OKRES, SEK = 30, 1.4, 12            # 1,4 s na pełne machnięcie tam i z powrotem
klatki_cyklu = round(FPS * OKRES)
cykl = []
for f in range(klatki_cyklu):
    t_img, t_a = ogon(f / klatki_cyklu)
    tlo = kot * (1 - t_a) + t_img * t_a  # ogon na wierzchu poza ciałem
    klatka = np.where(cialo, kot, tlo)   # ciało zasłania ogon
    cykl.append(klatka.astype(np.uint8))



proc = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "gray",
    "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-", "-c:v", "libx264", "-pix_fmt", "yuv420p",
    "-crf", "18", "-movflags", "+faststart", OUT], stdin=subprocess.PIPE)
for i in range(FPS * SEK // klatki_cyklu * klatki_cyklu):
    proc.stdin.write(cykl[i % klatki_cyklu].tobytes())
proc.stdin.close(); proc.wait()
print("gotowe", OUT, W, H)
