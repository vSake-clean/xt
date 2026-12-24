#!/usr/bin/env python3
"""Pionowe klipy 1080x1920 z trailera. Uzycie: zrob_klipy.py trailer.mp4 VT323.ttf katalog_roboczy [1 2 3]"""
import subprocess, sys, os
from PIL import Image, ImageDraw, ImageFont
SRC, FONT, TMP = sys.argv[1:4]
OUT = os.path.dirname(os.path.abspath(__file__))
W, H = 1080, 1920
# kadr zrodla bez paska szumu na dole
CH, CW = 704, 396

def napis(plik, bloki):
    """bloki: (tekst, rozmiar, kolor, y srodka, tlo)"""
    im = Image.new('RGBA', (W, H)); d = ImageDraw.Draw(im)
    for tekst, roz, kolor, y, tlo in bloki:
        f = ImageFont.truetype(FONT, roz)
        kw = dict(font=f, spacing=8, align='center', anchor='mm')
        b = d.multiline_textbbox((W/2, y), tekst, **kw)
        assert b[2]-b[0] <= 820, (tekst, b)
        if tlo: d.rectangle((b[0]-24, b[1]-20, b[2]+24, b[3]+20), fill=(0, 0, 0, 175))
        d.multiline_text((W/2+4, y+4), tekst, fill=(0, 0, 0, 255), **kw)
        d.multiline_text((W/2, y), tekst, fill=kolor, **kw)
    im.save(plik)

BIALY, SZARY, CZERW = (240, 238, 228, 255), (170, 168, 160, 255), (214, 60, 48, 255)
hak = lambda t: (t, 104, BIALY, 330, True)
dol = lambda t: (t, 80, BIALY, 1290, True)
KONIEC = [('HORROR DOM', 190, BIALY, 860, False),
          ('mapa do Minecrafta', 80, BIALY, 990, False),
          ('około 40 minut, 3 zakończenia\nautor: vSake', 64, SZARY, 1110, False)]
JASNO = {0: '0.5/0.5', 1: '0.3/0.42 0.6/0.75', 2: '0.15/0.2 0.3/0.5 0.6/0.85'}
# ujecie: start, koniec, srodek kadru x, poziom jasnosci, napis do usuniecia, [(od, do, bloki)] w czasie trailera
TYTUL = (77.25, 79.6, 640, 0, 'karta', [(77.35, 80, KONIEC)])
KLIPY = {
 '1-sms-od-brata': [
  (10.0, 15.4, 690, 1, (597, 32, 11.3, 99), [(10.0, 12.6, [hak('Rodzice wyjechali.\nBrat jest na górze.')]),
     (11.5, 15.4, [dol('Kuba łazi po górze.\nPrzynajmniej wiadomo,\nże żyje.')])]),
  (25.55, 30.0, 640, 1, (597, 32, 26.7, 99), [(26.9, 30, [dol('Przestało chodzić.\nW tej samej sekundzie.')])]),
  (30.4, 34.1, 640, 0, 'karta', [(30.6, 34.1, [('SMS od: Kuba', 72, SZARY, 760, False),
     ('z jakiej gory?', 140, BIALY, 890, False)]), (31.7, 34.1, [('jestem u olka\nod 16', 140, CZERW, 1080, False)])]),
  TYTUL],
 '2-telefon-na-997': [
  (34.35, 36.85, 660, 1, (597, 32, 0, 99), [(34.35, 36.85, [hak('Dzwonisz na 997.\nOni już wiedzą.')]), (35.0, 36.85, [dol('[997] Dyżurny, słucham.')])]),
  (36.9, 41.05, 670, 1, (576, 52, 0, 99), [(36.9, 40.6, [dol('[997] Lipowa siedem...\nMamy już zgłoszenie\nz tego adresu.')]),
     (40.6, 41.05, [dol('Sprzed minuty.')])]),
  (41.1, 44.05, 700, 1, None, [(41.1, 42.6, [dol('Sprzed minuty.')])]),
  (44.1, 47.45, 610, 2, (576, 52, 0, 99), [(44.1, 47.45, [dol('[997] Z tego samego\nnumeru. Nikt się\nnie odzywał.')])]),
  (47.55, 49.8, 640, 1, None, [(47.55, 49.8, [dol('Ktoś tylko gwizdał.')])]),
  (50.95, 57.3, 640, 2, (576, 52, 0, 99), [(50.95, 54.0, [dol('[997] Patrol jest\nza miastem, będzie\npo pierwszej.')]),
     (54.0, 57.3, [dol('Proszę się schować\ni nie zapalać światła.')])]),
  TYTUL],
 '3-nie-swiec': [
  (60.0, 65.3, 700, 1, None, [(60.0, 62.9, [hak('Schowaj się.\nI nie świeć.')])]),
  (65.35, 76.65, 610, 2, (597, 32, 0, 71.6), [(65.9, 70.5, [dol('Cicho. I pod żadnym\npozorem nie świecić.')])]),
  TYTUL],
}
for nazwa, ujecia in KLIPY.items():
    if sys.argv[4:] and nazwa[0] not in sys.argv[4:]: continue
    wej, fc, n, k = ['-i', SRC], [], 1, 0
    for i, (a, b, x, g, usun, teksty) in enumerate(ujecia):
        dl = b-a
        f = f'[0:v]trim={a}:{b},setpts=PTS-STARTPTS'
        # napisy trailera: (y, wysokosc, od, do); usuwane przed kadrowaniem, zeby nie zostaly ich brzegi
        if usun == 'karta': f += ',drawbox=x=290:y=240:w=700:h=280:color=0x101010:t=fill'
        elif usun: f += f",delogo=x=290:y={usun[0]}:w=700:h={usun[1]}:enable='between(t,{usun[2]-a:.3f},{usun[3]-a:.3f})'"
        f += (f",crop={CW}:{CH}:{x-CW//2}:0,hqdn3d=3:3:6:6,curves=master='0/0 0.075/0.012 {JASNO[g]} 1/1'"
              f',{"hue=s=0.7," if g == 2 else ""}scale={W}:{H}:flags=lanczos,noise=alls=3:allf=t,format=yuv420p[t{i}_0]')
        fc.append(f)
        for j, (p, q, bl) in enumerate(teksty):
            png = f'{TMP}/{nazwa}_{i}_{j}.png'; napis(png, bl); wej += ['-i', png]
            fc.append(f"[t{i}_{j}][{n}:v]overlay=enable='between(t,{p-a:.3f},{q-a:.3f})'[t{i}_{j+1}]"); n += 1
        fc.append(f'[t{i}_{len(teksty)}]setsar=1,fps=24[v{i}]')
        fc.append(f'[0:a]atrim={a}:{b},asetpts=PTS-STARTPTS,afade=t=in:d=0.03,afade=t=out:st={dl-0.06:.3f}:d=0.06[a{i}]')
    m = len(ujecia)
    fc.append(''.join(f'[v{i}][a{i}]' for i in range(m)) + f'concat=n={m}:v=1:a=1[v][a0x]')
    fc.append('[a0x]loudnorm=I=-15:TP=-1.5:LRA=11,aresample=48000,alimiter=limit=0.8:level=false[a]')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', *wej, '-filter_complex', ';'.join(fc), '-map', '[v]', '-map', '[a]',
        '-c:v', 'libx264', '-preset', 'medium', '-crf', '23', '-maxrate', '12M', '-bufsize', '24M', '-pix_fmt', 'yuv420p',
        '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', '-map_metadata', '-1', f'{OUT}/{nazwa}.mp4'], check=True)
    print(nazwa)
