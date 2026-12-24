#!/usr/bin/env python3
"""Rysunek stelaża napędu ciernego. Zmień wymiary poniżej i uruchom: python3 rysuj.py
Powstaje stelaz.html (potem render.js robi z niego PDF)."""
from math import sqrt, sin, cos, acos, atan2, degrees, radians, hypot

# --- WYMIARY DO ZMIERZENIA (mm) ---
R = 330      # promień tylnego koła z oponą
D = 170      # średnica koła hoverboarda
W = 147      # szerokość na tylnej osi, po zewnętrznych stronach haków
# --- ZAŁOŻENIA ---
WCISK = 3    # wciśnięcie w oponę
A = 120      # zawias - oś silnika
B = 230      # zawias - pręt przedni
T = 5        # grubość płaskownika
POD = 2      # podkładka
ALFA = 10    # odchylenie silnika do tyłu od pionu, stopnie
S1 = 230     # otwór zastrzału na nodze
S2 = (150, 105)  # górna śruba cybanta względem osi (przód, góra)
PODN = 35    # podniesienie silnika
P1, P2 = 300, 60 # otwory blokady: na nodze, na ramieniu

C = R + D/2 - WCISK
H = 5*round(sqrt(C*C + A*A)/5)        # oś koła - zawias, do 5 mm
a = radians(ALFA)
def rot(x, y):                        # +x przód, obrót do tyłu
    return (x*cos(a) - y*sin(a), x*sin(a) + y*cos(a))
O = (0, 0)
M = rot(0, C); Z = rot(-A, C); F = rot(B-A, C)
u = (Z[0]/hypot(*Z), Z[1]/hypot(*Z))
Q1 = (u[0]*S1, u[1]*S1); L1 = (u[0]*P1, u[1]*P1)
ZAS = 5*round(hypot(Q1[0]-S2[0], Q1[1]-S2[1])/5)
g = acos(A/hypot(A, C)); fi = PODN/A
fi = atan2(fi, sqrt(1-fi*fi))
BLOK = round(sqrt((H-P1)**2 + P2**2 - 2*(H-P1)*P2*cos(g+fi)))
RURA1, RURA2 = W, W + 2*T + 2*POD
PRET = 5*round((RURA2 + 2*T + 2*POD + 20 + 8)/5)
E = 20; E2 = 13
NOGA, ZASL, RAM, BLOKL = H+2*E, ZAS+2*E, B+2*E, BLOK+2*E2
K1, K2 = A-28, A+28
HAK = 150

INK, MID, LIGHT, ACC, PAP = '#22282b', '#7b8488', '#d3d6d3', '#b3401f', '#f4f2ec'
def n(v): return f'{v:.2f}'
class Pg:
    def __init__(s): s.o = []
    def line(s, p, q, c=INK, w=.35, d=''):
        s.o.append(f'<line x1="{n(p[0])}" y1="{n(p[1])}" x2="{n(q[0])}" y2="{n(q[1])}" stroke="{c}" stroke-width="{w}"' + (f' stroke-dasharray="{d}"' if d else '') + '/>')
    def circ(s, p, r, c=INK, w=.35, f='none', d=''):
        s.o.append(f'<circle cx="{n(p[0])}" cy="{n(p[1])}" r="{n(r)}" stroke="{c}" stroke-width="{w}" fill="{f}"' + (f' stroke-dasharray="{d}"' if d else '') + '/>')
    def poly(s, pts, c=INK, w=.35, f='none', d='', close=True):
        t = 'polygon' if close else 'polyline'
        s.o.append(f'<{t} points="' + ' '.join(f'{n(x)},{n(y)}' for x, y in pts) + f'" stroke="{c}" stroke-width="{w}" fill="{f}" stroke-linejoin="round"' + (f' stroke-dasharray="{d}"' if d else '') + '/>')
    def rect(s, x, y, sz, hh, **k): s.poly([(x, y), (x+sz, y), (x+sz, y+hh), (x, y+hh)], **k)
    def text(s, p, t, z=3.2, c=INK, an='start', r=0, b=False, halo=False):
        h = f' paint-order="stroke" stroke="{PAP}" stroke-width="1.6" stroke-linejoin="round"' if halo else ''
        s.o.append(f'<text x="{n(p[0])}" y="{n(p[1])}" font-size="{z}" fill="{c}" text-anchor="{an}"' + (' font-weight="700"' if b else '') + (f' transform="rotate({n(r)} {n(p[0])} {n(p[1])})"' if r else '') + h + f'>{t}</text>')
    def bar(s, p, q, sz, e, **k):
        L = hypot(q[0]-p[0], q[1]-p[1]); ux, uy = (q[0]-p[0])/L, (q[1]-p[1])/L; h = sz/2
        a0 = (p[0]-ux*e, p[1]-uy*e); b0 = (q[0]+ux*e, q[1]+uy*e)
        s.poly([(a0[0]-uy*h, a0[1]+ux*h), (b0[0]-uy*h, b0[1]+ux*h), (b0[0]+uy*h, b0[1]-ux*h), (a0[0]+uy*h, a0[1]-ux*h)], **k)
    def dim(s, p, q, off, t, z=3.3, c=ACC, side=0):
        L = hypot(q[0]-p[0], q[1]-p[1]); ux, uy = (q[0]-p[0])/L, (q[1]-p[1])/L; nx, ny = -uy, ux
        a0 = (p[0]+nx*off, p[1]+ny*off); b0 = (q[0]+nx*off, q[1]+ny*off); sg = 1 if off > 0 else -1
        for i, j in ((p, a0), (q, b0)):
            s.line((i[0]+nx*sg*.8, i[1]+ny*sg*.8), (j[0]+nx*sg*1.2, j[1]+ny*sg*1.2), c, .16)
        s.line(a0, b0, c, .22)
        for e0, k in ((a0, 1), (b0, -1)):
            s.poly([e0, (e0[0]+k*ux*2+nx*.55, e0[1]+k*uy*2+ny*.55), (e0[0]+k*ux*2-nx*.55, e0[1]+k*uy*2-ny*.55)], c=c, w=.05, f=c)
        ang = degrees(atan2(uy, ux))
        if ang > 90: ang -= 180
        if ang <= -90: ang += 180
        r = radians(ang); m = ((a0[0]+b0[0])/2, (a0[1]+b0[1])/2)
        if side: m = (b0[0]+ux*side, b0[1]+uy*side) 
        s.text((m[0]+sin(r)*1, m[1]-cos(r)*1), t, z, c, 'middle', ang, True, True)
    def tag(s, p, q, t):
        s.line(p, q, INK, .2); s.circ(p, .5, f=INK, w=.1); s.circ(q, 3, f=PAP, w=.3); s.text((q[0], q[1]+1.2), t, 3.4, an='middle', b=True)
    def head(s, t, sub, nr):
        s.text((12, 15), t, 6, b=True); s.text((12, 20.5), sub, 3.2, MID)
        s.text((285, 15), f'{nr}/3', 4, MID, 'end'); s.line((12, 24), (285, 24), INK, .35)
    def rows(s, x, y, rows, z=3.1, lh=4.5):
        for r in rows:
            if isinstance(r, tuple):
                s.text((x, y), r[0], 3.9, b=True); y += 5.4
            elif r == '': y += 2.2
            else: s.text((x, y), '\u00a0'*(len(r)-len(r.lstrip())) + r.lstrip(), z); y += lh
        return y
    def svg(s): return '<section><svg viewBox="0 0 297 210">' + ''.join(s.o) + '</svg></section>'

# ---------- 1: widok z boku ----------
p = Pg(); p.head('Stelaż silnika: widok z boku', 'Lewa strona roweru, przód po lewej (jak na zdjęciu). Wymiary w mm. Nie mierzyć linijką z rysunku.', 1)
k = 1/3.45; X0, Y0 = 112, 180
def m(q): return (X0 - q[0]*k, Y0 - q[1]*k)
p.o.append('<clipPath id="c1"><rect x="8" y="26" width="194" height="172"/></clipPath><g clip-path="url(#c1)">')
p.circ(O and m(O), R*k, MID, .4); p.circ(m(O), (R-48)*k, MID, .25); p.circ(m(O), (R-62)*k, MID, .25); p.circ(m(O), 22*k, MID, .25)
tc = lambda x: 47+.158*x
p.poly([m((60, tc(60)+28)), m((420, tc(420)+28)), m((420, tc(420)-28)), m((60, tc(60)-28))], c=MID, w=.3, f=LIGHT)
p.poly([m(q) for q in ((62, 85), (40, 92), (-6, 92), (-14, 60), (-30, 42), (-24, 8), (-8, -14), (12, -12), (40, 22), (66, 24))], c=MID, w=.3, f=LIGHT)
for q in ((-13, 86), (-31, 39)): p.circ(m(q), 5*k, MID, .3, LIGHT); p.circ(m(q), 3*k, MID, .25, PAP)
p.o.append('</g>')
p.text(m((275, 86)), 'srebrny wahacz', 3, INK, 'middle', 9)
p.circ(m(M), D/2*k, INK, .4, '#e6e3da'); p.circ(m(M), D/2*k-4, MID, .2)
# zastrzał, noga, cybant, ramię, kątownik
cy = S2[0]; p.rect(m((cy+15, 0))[0], m((0, S2[1]+15))[1], 30*k, 100*k, f='#e6e3da', w=.3)
p.circ(m((cy, S2[1]-72)), 4*k, f=PAP)
p.bar(m(O), m(Z), 30*k, E*k, f='#c9c5b8', w=.4)
p.bar(m(Q1), m(S2), 30*k, E*k, f='#dcd8cc', w=.4)
ka = [rot(-40, C+20), rot(40, C+20), rot(40, C+16), rot(-40, C+16)]
p.bar(m(Z), m(F), 30*k, E*k, f='#dcd8cc', w=.4); p.poly([m(q) for q in ka], f=INK, w=.2)
p.line(m(L1), m(rot(P2-A, C)), INK, .3, '1.4 1')
hk = (Q1[0]+(S2[0]-Q1[0])*HAK/ZAS, Q1[1]+(S2[1]-Q1[1])*HAK/ZAS)
p.line(m(F), m(hk), ACC, .9, '2 .8')
for q, r in ((O, 5.2), (Q1, 4.2), (S2, 4.5), (Z, 5.2), (F, 5.2), (hk, 4.2), (rot(K1-A, C), 3.2), (rot(K2-A, C), 3.2)): p.circ(m(q), r*k, f=PAP)
p.circ(m(O), 10*k, w=.3)
p.circ(m(M), 8*k, MID, .25, d='1 .8'); p.line((m(M)[0]-4, m(M)[1]), (m(M)[0]+4, m(M)[1]), MID, .15); p.line((m(M)[0], m(M)[1]-4), (m(M)[0], m(M)[1]+4), MID, .15)
# wymiary
p.dim(m(O), m(Z), 24, f'{H}'); p.dim(m(O), m(Q1), 14, f'{S1}')
p.dim(m(F), m(Z), -31, f'{B}'); p.dim(m(M), m(Z), -25.5, f'{A}')
p.dim(m(Q1), m(S2), 11, f'{ZAS} *')
b0 = (m(O)[0], m(O)[1]); 
p.dim((m((S2[0], 0))[0], Y0), (X0, Y0), 12, f'{S2[0]}')
rr = radians(200); e1 = (X0 - R*k*cos(rr), Y0 - R*k*sin(rr))
p.line(m(O), (X0-R*k*cos(radians(158))*1, Y0-R*k*sin(radians(158))), ACC, .22)
q = (X0-R*k*cos(radians(158))*.72, Y0-R*k*sin(radians(158))*.72); p.text((q[0], q[1]-1.2), f'R {R}', 3.3, ACC, 'middle', -22, True, True)
q = m(rot(-36, C+48)); p.text(q, f'Ø {D}', 3.3, ACC, 'middle', 0, True, True)
# oznaczenia
p.tag(m((u[0]*345, u[1]*345)), (m((u[0]*345, 0))[0]+36, m((0, u[1]*330))[1]), 'A')
p.tag(m((Q1[0]+(S2[0]-Q1[0])*.8, Q1[1]+(S2[1]-Q1[1])*.8)), (m((190, 0))[0], m((0, 205))[1]), 'B')
p.tag(m(rot(B-A-24, C)), (m((130, 0))[0], m((0, 440))[1]), 'C')
dm = rot(P2-A, C); p.tag(m(((L1[0]*.6+dm[0]*.4), (L1[1]*.6+dm[1]*.4))), (m((10, 0))[0], m((0, 262))[1]), 'D')
p.tag(m((cy+8, S2[1]-50)), (m((215, 0))[0], m((0, -8))[1]), 'E')
p.text(m((62, 330)), 'guma', 3, ACC, 'end', b=True, halo=True)
p.text((m(Z)[0]+7, m(Z)[1]-3.5), 'zawias M10', 3, halo=True); p.text((m(F)[0]-5, m(F)[1]+6.5), 'pręt M10', 3, an='end', halo=True)
p.line((26, 203), (14, 203), INK, .4); p.poly([(12, 203), (16, 201.8), (16, 204.2)], f=INK); p.text((28, 204.1), 'przód roweru', 3)
y = p.rows(210, 33, [('Najpierw zmierz',),
 f'R: promień koła z oponą ({R})', f'D: średnica koła silnika ({D})', f'W: szerokość na tylnej osi, po', f'     zewnętrznych stronach haków ({W})', 'Gwint osi: po dodaniu 5 mm nakrętka', 'musi złapać na całej wysokości.', 'Obwód wahacza: pod niego cybant.', '',
 'W nawiasach wartości przyjęte.', f'Gdy R lub D wyjdzie inne:', 'H = pierwiastek z', '      (R + D/2 - 3)² + 120²', f'czyli tutaj {H}. Różnica do 5 mm', 'nie przeszkadza, zawias ją zbierze.', '',
 ('Części',), 'A  noga, 2 szt.', 'B  zastrzał, 2 szt.', 'C  ramię silnika, 2 szt.', 'D  blokada podniesienia, 1 szt.', '     (prawa strona, linia kreskowa)', 'E  płytka cybanta, 2 szt.', '',
 ('Ważne',), '* Dolny otwór zastrzału wierć na', 'końcu, po przyłożeniu do roweru.', 'Zawias MUSI być za silnikiem. Wtedy', 'opór sam dociska go do opony.', 'Całość trzyma się osi i wahacza,', 'nic nie dotyka niebieskiej ramy.', 'Gdy wahacz jest szerszy niż hak,', 'wyrównaj zastrzał B podkładkami.'])
page1 = p.svg()

# ---------- 2: widok z góry + pozycje ----------
p = Pg(); p.head('Widok z góry i dwie pozycje', 'Prostokąt z ramion obraca się na zawiasie. Przód roweru u góry.', 2)
k2 = 1/2.0; cx, zy = 88, 170
def t(x, y): return (cx + x*k2, zy - y*k2)   # x w prawo, y od zawiasu do przodu
def tr(x, y, sz, hh, **kw): q = t(x, y+hh); p.rect(q[0], q[1], sz*k2, hh*k2, **kw)
tr(-26, -28, 52, 298, c=MID, w=.25, f=LIGHT); p.text(t(0, -23), 'opona', 3, MID, 'middle')
i1 = W/2; i2 = RURA2/2
tr(-i1, -8.5, W, 17, f='#e6e3da'); tr(-i2, B-8.5, RURA2, 17, f='#e6e3da')
for sg in (-1, 1):
    x = sg*i1 if sg > 0 else -i1-T
    tr(x, -15, T, 30, f=INK)
    x = i2 if sg > 0 else -i2-T
    tr(x, -E, T, B+2*E, f='#c9c5b8')
    for yy in (0, B):
        xo = i2+T if sg > 0 else -i2-T-POD-10
        tr(xo, yy-8.5, POD+10, 17, f='#a9aca8')
tr(-22, A-D/2, 46, D, f='#dcd8cc', w=.4); p.text(t(1, A+20), 'silnik', 3.4, INK, 'middle', b=True)
tr(-i2+4, A-8, i2-22-4-6, 16, f=PAP, w=.35)
tr(-i2, A-40, 40, 4 if False else 80, c=INK, w=.3, d='1.4 1')
for yy in (K1, K2): tr(-i2-T-4, yy-4, 4, 8, f='#a9aca8', w=.25)
tr(i2+T, P2-12, T, 144+24, f='#e6e3da', w=.3)
p.dim(t(-i1, -15), t(i1, -15), 12, f'W = {W}  (rura 1)'); p.dim(t(-i2, B+8.5), t(i2, B+8.5), -14, f'W + 14 = {RURA2}  (rura 2)')
p.dim(t(-i2-T-12, 0), t(-i2-T-12, B), -14, f'{B}'); p.dim(t(-i2-T-12, 0), t(-i2-T-12, A), -7, f'{A}')
p.tag(t(-i1-2, -11), (t(-i1, 0)[0]-14, t(0, -34)[1]), 'A'); p.tag(t(i2+2, 25), (t(i2, 0)[0]+14, t(0, 10)[1]), 'C'); p.tag(t(i2+T+3, 150), (t(i2, 0)[0]+14, t(0, 165)[1]), 'D')
p.tag(t(-i2+20, A+34), (t(-i2, 0)[0]-9, t(0, B+30)[1]), 'F')
p.text((12, 199.5), 'Kolejność na zawiasie: nakrętka, podkładka, C, podkładka, A, rura 1, A, podkładka, C, podkładka, nakrętka.', 3)
p.text((12, 204), 'Nakrętki samohamowne dokręć tylko do skasowania luzu, ramiona mają się obracać.', 3)
p.text((152, 34), 'F: mocowanie osi silnika', 3.9, b=True)
p.rows(152, 39.6, ['Kątownik 40×40×4, długość 80, przykręcony od środka do lewego', 'ramienia. Półka u góry, pod nią wycięty z hoverboarda uchwyt osi.',
 'Otwory w półce trasuj z prawdziwego uchwytu, każdy jest inny.', f'Kabel wychodzi z końca osi: zostaw min. 10 mm do ramienia.', f'Miejsca od środka opony do ramienia: {i2:.0f} mm. Jeśli brakuje,', 'przesuń silnik w bok, do 10 mm nie szkodzi.'], 3, 4.3)
def poz(xc, yc, lift, title):
    s = 1/5.6
    def z(q): return (xc - q[0]*s, yc - q[1]*s)
    f0 = fi if lift else 0
    def arm(d):  # punkt na ramieniu w odległości d od zawiasu
        an = a + f0; return (Z[0]+d*cos(an), Z[1]+d*sin(an))
    r0, r1 = radians(64), radians(124); pts = [z((R*cos(r0+(r1-r0)*i/40), R*sin(r0+(r1-r0)*i/40))) for i in range(41)]
    p.poly(pts, c=MID, w=.5, close=False)
    pts = [z(((R-48)*cos(r0+(r1-r0)*i/40), (R-48)*sin(r0+(r1-r0)*i/40))) for i in range(41)]; p.poly(pts, c=MID, w=.25, close=False)
    p.circ(z(arm(A)), D/2*s, INK, .4, '#dcd8cc')
    p.bar(z((u[0]*190, u[1]*190)), z(Z), 30*s, 15*s, f='#c9c5b8'); p.bar(z(arm(0)), z(arm(B)), 30*s, E*s, f='#e6e3da')
    pp = z(arm(P2)); 
    if lift: p.bar(pp, z(L1), 24*s, E2*s, f=ACC, c=ACC)
    else: p.bar(pp, z(arm(P2+BLOK)), 20*s, 10*s, f=ACC, c=ACC); p.line(z(arm(B)), z((hk[0]*.6+arm(B)[0]*.4, 235)), ACC, .8, '2 .8')
    for d in (0, B): p.circ(z(arm(d)), 5*s, f=PAP, w=.25)
    p.text((xc+6, 77), title, 3.7, INK, 'middle', b=True)
poz(177, 180, False, 'Napęd włączony'); poz(246, 180, True, 'Tylko pedały')
p.rows(152, 162, ['Guma ciągnie w dół, silnik', 'leży na oponie. Blokada D', 'złożona wzdłuż ramienia.', 'Naciąg na start ok. 5 kg.', 'Ślizga się: naciągnij mocniej.'], 3, 4.3)
p.rows(221, 162, [f'Unieś silnik o {PODN} mm i przełóż', 'sworzeń: D łączy ramię z nogą.', f'Do opony zostaje ok. {PODN-WCISK} mm,', 'pedałujesz bez oporu.', 'Kabel przypnij do nogi.'], 3, 4.3)
p.line((152, 70), (285, 70), MID, .2)
page2 = p.svg()

# ---------- 3: części ----------
p = Pg(); p.head('Części do wycięcia i wiercenia', 'Płaskownik stalowy 30×5. Otwory w osi płaskownika. Liczby od środka pierwszego otworu, w mm.', 3)
k3 = 1/3.3; x0 = 24
def czesc(y, nazwa, L, e, otw, uw):
    p.text((12, y-10.8), nazwa, 3.7, b=True); p.text((12+len(nazwa)*1.85+3, y-10.8), uw, 3, MID)
    p.rect(x0-e*k3, y-15*k3, L*k3, 30*k3, f='#dcd8cc', w=.4)
    for i, (d, dia) in enumerate(otw):
        q = (x0+d*k3, y); p.circ(q, max(dia/2*k3, .9), f=PAP, w=.3)
        p.line((q[0], y+15*k3+.6), (q[0], y+15*k3+3), ACC, .2)
        p.text((q[0], y+15*k3+6.2), str(d), 3.3, ACC, 'middle', b=True); p.text((q[0], y-15*k3-1.2), f'Ø{dia}'.replace('.', ','), 2.7, MID, 'middle')
y = 44; st = 28.6
czesc(y, 'A  noga, 2 szt.', NOGA, E, [(0, 10.5), (S1, 8.5), (P1, 8.5), (H, 10.5)], f'długość {NOGA}, otwór {P1} tylko w prawej'); y += st
czesc(y, 'C  ramię lewe (silnik), 1 szt.', RAM, E, [(0, 10.5), (K1, 6.5), (K2, 6.5), (B, 10.5)], f'długość {RAM}'); y += st
czesc(y, 'C  ramię prawe, 1 szt.', RAM, E, [(0, 10.5), (P2, 8.5), (P2+BLOK, 8.5), (B, 10.5)], f'długość {RAM}'); y += st
czesc(y, 'B  zastrzał, 2 szt.', ZASL, E, [(0, 8.5), (HAK, 8.5), (ZAS, 8.5)], f'długość {ZASL}, otwór {ZAS} wierć po przymiarce, {HAK} na hak gumy'); y += st
czesc(y, 'D  blokada, 1 szt.', BLOKL, E2, [(0, 8.5), (BLOK, 8.5)], f'długość {BLOKL}'); y += st
czesc(y, 'E  płytka cybanta, 2 szt.', 100, 14, [(0, 8.5), (72, 8.5)], 'długość 100, rozstaw 72 dopasuj do cybanta')
s1 = 2*NOGA; s2 = 2*ZASL+RAM; s3 = RAM+BLOKL+200
assert max(s1, s2, s3) < 985
p.rows(196, 33, [('Cięcie: 3 płaskowniki po 1 m',), f'1:  {NOGA} + {NOGA}', f'2:  {ZASL} + {ZASL} + {RAM}', f'3:  {RAM} + {BLOKL} + 100 + 100', '',
 ('Pręty i rurki',), f'Pręt gwintowany M10: 2 × {PRET}', f'Rurka 1, wewnątrz min. 10,5: {RURA1} (= W)', f'Rurka 2, taka sama: {RURA2} (= W + 14)', '',
 ('Śruby',), '4 nakrętki samohamowne M10, 8 podkładek', '3 śruby M8×25 z nakr. samohamownymi:', '     2 do zastrzałów, 1 do blokady D', '2 śruby M6×20 do kątownika + do uchwytu', '1 sworzeń 8 mm z zawleczką (blokada)', '2 cybanty M8 na wahacz, ok. 60 mm', 'Kątownik 40×40×4, długość 80', 'Guma z hakami + pasek zabezpieczający', '',
 ('Kolejność',), '1. Wytnij A i C, skręć na zawiasie.', '2. Załóż nogi na tylną oś, na zewnątrz haka.', '3. Załóż silnik, ustaw go nad oponą.', '4. Przyłóż B, zaznacz otwór, wywierć.', '5. Pod cybanty daj kawałek dętki.', '6. Dokręć, zakręć kołem, sprawdź hamulec.', '7. Usiądź i dobij amortyzator: do siodła', '    ma zostać min. 40 mm.'], 3.1, 4.6)
page3 = p.svg()

open('stelaz.html', 'w').write(f'''<!doctype html><html lang="pl"><meta charset="utf-8"><title>Stelaż silnika</title>
<style>@page{{size:297mm 210mm;margin:0}}body{{margin:0;background:{PAP}}}section{{width:297mm;height:210mm;break-after:page;background:{PAP}}}section:last-child{{break-after:auto}}svg{{display:block;width:100%;height:100%;font-family:"Liberation Sans",Arial,sans-serif}}</style>{page1}{page2}{page3}</html>''')
print(dict(H=H, C=C, ZAS=ZAS, BLOK=BLOK, NOGA=NOGA, ZASL=ZASL, RAM=RAM, BLOKL=BLOKL, PRET=PRET, RURA2=RURA2, ciecie=(s1, s2, s3)))
print('zawias', Z, 'silnik', M, 'pret przedni', F, 'luz pret-opona', hypot(*F)-R-8.5, 'luz pret-silnik', B-A-D/2-8.5)
