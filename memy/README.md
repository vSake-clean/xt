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
