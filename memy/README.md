# Memy

Generator memów z kotem (szablon: `kot_oryginal.jpg`, screen z telefonu).

## Użycie

```bash
python3 generuj.py kot_oryginal.jpg
```

Skrypt wycina kota ze screena i dokleja czarne napisy nad i pod obrazkiem. Wymaga Pillow i fontu DejaVu Sans Bold.
Nowy mem to jedna linijka w liście `memy` w `generuj.py`: `(nazwa_pliku, tekst_gora, tekst_dol)`. Znak `\n` łamie linię, a pusty dół oznacza mem tylko z napisem u góry.

## Gotowe memy

`kot_lodowka.png`, `kot_klasa.png`, `kot_niekoty.png`, `kot_klawiatura.png`, `kot_chipsy.png`

## Czysty kot i GIF z machającym ogonem

```bash
python3 animuj.py kot_oryginal.jpg
```

Daje `kot.png` (oryginalny kot bez interfejsu telefonu) i `kot.gif` (16 klatek, kot macha ogonem w pętli).

## Film MP4: machanie ogonem od lewa do prawa

```bash
python3 film.py kot_oryginal.jpg kot_ogon.mp4
```

`kot_ogon.mp4`: 1320×950, 30 kl./s, H.264, około 11 s. Ogon jest narysowany od nowa i macha pełnym zakresem: od pionu (w lewo, nad głowę) do leżenia płasko w prawo. Ruch jest jak u bicza, czyli końcówka zostaje lekko w tyle. Cykl ma 1,4 s i kończy się dokładnie tam, gdzie zaczyna, więc film zapętla się bez szwu. Za kolcami kota ogon się chowa. Wymaga ffmpeg z libx264.
