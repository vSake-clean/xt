# figura_hd.py - ostra figura w duzej rozdzielczosci z malej (135 px) figury ze zrzutu chess.com.
# Figury "neo" sa plaskie (kontur, korpus, cienie, blyski), wiec zamiast rozmazanego powiekszania:
# 1) znajdujemy kilka plaskich kolorow figury (k-srednie), 2) powiekszamy z nadprobkowaniem i przypisujemy
# kazdemu pikselowi najblizszy kolor, 3) wygladzamy granice obszarow (rozmycie masek + najwiekszy),
# 4) ostra krawedz alfa, 5) zmniejszamy 2x z antyaliasingiem. Wynik wyglada jak grafika wektorowa.
import numpy as np
from PIL import Image
from scipy import ndimage
from scipy.cluster.vq import kmeans2

_cache = {}

def piece_hd(p, size=1024, k=6, smooth=.85):
    """p = 'wN', 'bN', ... (z assets.sprites); size = bok wyniku w px. Zwraca RGBA."""
    key = (p, size, k, smooth)
    if key in _cache: return _cache[key].copy()
    from assets import sprites as SPR
    rgb, a = SPR[p]
    n = rgb.shape[0]
    ss = size * 2                                      # nadprobkowanie
    f = ss / n
    opaque = a > .95
    pts = rgb[ndimage.binary_erosion(opaque, iterations=1)].reshape(-1, 3)
    rng = np.random.default_rng(0)
    cent, _ = kmeans2(pts.astype(float), k, seed=rng, minit='++')
    # usun prawie identyczne kolory
    keep = []
    for c in cent:
        if all(np.linalg.norm(c - q) > 12 for q in keep): keep.append(c)
    cent = np.array(keep)
    big = np.asarray(Image.fromarray(rgb.clip(0, 255).astype(np.uint8)).resize((ss, ss), Image.BICUBIC)).astype(float)
    abig = np.asarray(Image.fromarray((a * 255).astype(np.uint8)).resize((ss, ss), Image.BICUBIC)).astype(float) / 255
    d = ((big[:, :, None, :] - cent[None, None, :, :]) ** 2).sum(-1)
    lab = d.argmin(-1)
    sig = f * smooth
    score = np.stack([ndimage.gaussian_filter((lab == i).astype(np.float32), sig) for i in range(len(cent))], -1)
    lab = score.argmax(-1)
    out = cent[lab]
    al = ndimage.gaussian_filter(abig, f * .7)
    inside = al > .5
    dist = ndimage.distance_transform_edt(inside)
    ink = cent[np.argmin(cent.sum(1))]                 # najciemniejszy kolor = kontur
    out[inside & (dist < f * 1.6)] = ink               # pelny kontur przy samej krawedzi (bez szarej poswiaty)
    al = np.clip((al - .5) * 12.0 + .5, 0, 1)          # ostra, gladka krawedz
    img = Image.fromarray(np.dstack([out, al * 255]).clip(0, 255).astype(np.uint8), 'RGBA').resize((size, size), Image.LANCZOS)
    _cache[key] = img
    return img.copy()

if __name__ == '__main__':
    import sys, os
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    out = sys.argv[1] if len(sys.argv) > 1 else 'figury_hd.png'
    sheet = Image.new('RGBA', (2 * 1024 + 30, 1024 + 20), (120, 120, 120, 255))
    for i, p in enumerate(('bN', 'wN')):
        sheet.alpha_composite(piece_hd(p), (10 + i * 1034, 10))
    sheet.save(out)
